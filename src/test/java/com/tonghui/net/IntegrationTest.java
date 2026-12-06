package com.tonghui.net;

import com.tonghui.contract.CanvasListener;
import com.tonghui.contract.CanvasService;
import com.tonghui.contract.ConnectionState;
import com.tonghui.contract.Mode;
import com.tonghui.contract.NetListener;
import com.tonghui.contract.Operation;
import com.tonghui.contract.Role;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/**
 * B 部分「网络与权限」端到端集成自测（单 JVM 内起真实 Socket 多端）。
 * 覆盖：建课堂、加入、教师操作广播、未授权被服务端拒绝、点名授权、撤销、
 * 全员可画、中途加入历史回放、翻页广播、断线成员列表更新、权限策略与令牌过期。
 * <p>
 * 运行：java -cp out/classes com.tonghui.net.IntegrationTest
 * 结果同时写入 out/integration-test.log（UTF-8）。
 */
public class IntegrationTest {

    private static final StringBuilder LOG = new StringBuilder();
    private static int pass = 0;
    private static int fail = 0;

    public static void main(String[] args) {
        try {
            run();
        } catch (Throwable t) {
            log("FATAL 未捕获异常: " + t);
            for (StackTraceElement e : t.getStackTrace()) {
                log("    at " + e);
            }
            fail++;
        } finally {
            log("");
            log("================ 结果: PASS=" + pass + "  FAIL=" + fail + " ================");
            try {
                Files.writeString(Path.of("out", "integration-test.log"), LOG.toString(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                System.err.println("写日志失败: " + e);
            }
            System.out.println("PASS=" + pass + " FAIL=" + fail);
            System.out.println("日志已写入 out/integration-test.log");
            if (fail > 0) {
                System.exit(1);
            }
        }
    }

    private static void run() throws Exception {
        log("=========== 素笺 B 部分 · 网络与权限 集成自测 ===========");

        // ---------- 0. 权限策略与令牌单元校验 ----------
        log("");
        log("[0] 权限策略 PermissionPolicy / 令牌过期");
        long now = System.currentTimeMillis();
        AuthToken tokS1 = new AuthToken("S1", "t", now + 10_000);
        check("教师始终可提交",
                PermissionPolicy.canSubmit(Role.TEACHER, "teacher", Mode.TEACHER_ONLY, null, now));
        check("仅教师模式下学生不可提交",
                !PermissionPolicy.canSubmit(Role.STUDENT, "S1", Mode.TEACHER_ONLY, tokS1, now));
        check("点名模式下被授权学生可提交",
                PermissionPolicy.canSubmit(Role.STUDENT, "S1", Mode.POINTED, tokS1, now));
        check("点名模式下其他学生不可提交",
                !PermissionPolicy.canSubmit(Role.STUDENT, "S2", Mode.POINTED, tokS1, now));
        check("全员可画模式下任意学生可提交",
                PermissionPolicy.canSubmit(Role.STUDENT, "S9", Mode.ALL_CAN_DRAW, null, now));
        check("令牌过期后不可提交",
                !PermissionPolicy.canSubmit(Role.STUDENT, "S1", Mode.POINTED, tokS1, now + 20_000));

        // ---------- 1. 建课堂 + 加入 ----------
        log("");
        log("[1] 课堂连接");
        SocketNetService teacher = new SocketNetService("胡老师", "TEACHER");
        Recorder tr = new Recorder("teacher");
        teacher.addListener(tr);
        teacher.host(0);
        int port = teacher.hostPort();
        check("教师端创建课堂成功(随机端口 " + port + ")", port > 0);

        if (port <= 0) {
            return;
        }

        SocketNetService s1 = new SocketNetService("李同学", "STUDENT");
        SocketNetService s2 = new SocketNetService("王同学", "STUDENT");
        Recorder r1 = new Recorder("s1");
        Recorder r2 = new Recorder("s2");
        s1.addListener(r1);
        s2.addListener(r2);
        r1.net = s1;
        r2.net = s2;

        s1.join("127.0.0.1", port);
        s2.join("127.0.0.1", port);
        await(() -> tr.members.size() >= 3 && r1.members.size() >= 3 && r2.members.size() >= 3, 4000);
        check("三名成员在线(教师+2学生)", tr.members.size() == 3 && r1.members.size() == 3 && r2.members.size() == 3);
        log("   教师视角成员: " + tr.members);
        log("   学生1视角成员: " + r1.members);
        log("   学生1 id=" + r1.selfId + "，学生2 id=" + r2.selfId);

        String s1Id = r1.selfId;
        String s2Id = r2.selfId;

        // ---------- 2. 教师操作广播 ----------
        log("");
        log("[2] 教师操作排序广播");
        teacher.send(Operation.of("ADD", "fig-1", "{\"shape\":\"rect\"}", "teacher"));
        await(() -> r1.canvas.count() >= 1 && r2.canvas.count() >= 1, 3000);
        check("教师操作广播到两名学生(各 1 条)", r1.canvas.count() == 1 && r2.canvas.count() == 1);
        check("全局 seq 从 1 开始递增", r1.canvas.lastSeq() == 1 && r2.canvas.lastSeq() == 1);

        // ---------- 3. 未授权学生被服务端强校验拒绝 ----------
        log("");
        log("[3] 服务端权限强校验（旁路本地预判直接上行）");
        s1.forceSubmitForTest(Operation.of("ADD", "fig-x", "{}", s1Id));
        await(() -> r1.errors.size() >= 1, 3000);
        Thread.sleep(150);
        check("未授权学生1收到服务端拒绝错误", r1.errors.size() >= 1);
        check("被拒操作未广播到学生2", r2.canvas.count() == 1);
        check("被拒操作未同步到教师", tr.canvas.count() == 0);
        log("   学生1错误: " + (r1.errors.isEmpty() ? "-" : r1.errors.get(r1.errors.size() - 1)));

        // ---------- 4. 点名授权 ----------
        log("");
        log("[4] 点名授权");
        teacher.sendAuth(s1Id, 5000);
        await(() -> r1.mode != null && r1.mode.equals("POINTED") && r1.authGrants.size() >= 1, 3000);
        check("学生1进入 POINTED 模式并收到授权", r1.mode != null && r1.mode.equals("POINTED") && r1.authGrants.size() >= 1);
        check("学生2在 POINTED 模式下仍只读", !r2.canDrawLocal());
        check("学生1本地判定可批注", s1.canDrawLocal());

        int teacherBefore = tr.canvas.count();
        int s2Before = r2.canvas.count();
        s1.send(Operation.of("ADD", "fig-2", "{\"shape\":\"circle\"}", s1Id));
        await(() -> tr.canvas.count() == teacherBefore + 1 && r2.canvas.count() == s2Before + 1, 3000);
        check("被授权学生1操作被接受并广播(教师+学生2各 +1)",
                tr.canvas.count() == teacherBefore + 1 && r2.canvas.count() == s2Before + 1);
        check("学生1不重复应用自己的操作", r1.canvas.count() == 1);

        // ---------- 5. 撤销授权 ----------
        log("");
        log("[5] 撤销授权");
        teacher.sendRevoke(s1Id);
        await(() -> r1.mode != null && r1.mode.equals("TEACHER_ONLY"), 3000);
        check("撤销后回到仅教师模式", r1.mode != null && r1.mode.equals("TEACHER_ONLY"));
        check("撤销后学生1不可再批注", !s1.canDrawLocal());
        check("学生1收到撤销事件", r1.authRevokes.size() >= 1);

        // ---------- 6. 全员可画 ----------
        log("");
        log("[6] 全员可画切换");
        teacher.setAllCanDraw(true);
        await(() -> r2.mode != null && r2.mode.equals("ALL_CAN_DRAW"), 3000);
        check("切换全员可画广播成功", r2.mode != null && r2.mode.equals("ALL_CAN_DRAW"));
        check("全员可画下学生2判定可批注", s2.canDrawLocal());
        int t2 = tr.canvas.count();
        s2.send(Operation.of("ADD", "fig-3", "{\"shape\":\"line\"}", s2Id));
        await(() -> tr.canvas.count() == t2 + 1, 3000);
        check("全员可画下学生2操作被接受", tr.canvas.count() == t2 + 1);

        // ---------- 7. 中途加入历史回放 ----------
        log("");
        log("[7] 中途加入历史回放");
        int expectedHistory = 3; // op1(教师) + op2(学生1) + op3(学生2)
        SocketNetService s3 = new SocketNetService("赵同学", "STUDENT");
        Recorder r3 = new Recorder("s3");
        s3.addListener(r3);
        r3.net = s3;
        s3.join("127.0.0.1", port);
        await(() -> r3.canvas.count() >= expectedHistory && r3.identity != null, 4000);
        check("中途加入学生3收到完整历史回放(" + expectedHistory + " 条)", r3.canvas.count() == expectedHistory);
        check("学生3收到成员列表(4 人)", r3.members.size() == 4);

        // ---------- 8. 翻页广播 ----------
        log("");
        log("[8] 翻页广播");
        teacher.sendPage(2, 5);
        await(() -> r1.page == 2 && r3.page == 2, 3000);
        check("翻页广播到各端(page=2)", r1.page == 2 && r3.page == 2);

        // ---------- 9. 断线成员列表更新 ----------
        log("");
        log("[9] 断线处理");
        int mBefore = tr.members.size();
        s2.leave();
        await(() -> tr.members.size() == mBefore - 1, 3000);
        check("学生2离开后在线列表更新", tr.members.size() == mBefore - 1);
        log("   离开后教师视角成员: " + tr.members);

        // ---------- 10. 连接失败提示 ----------
        log("");
        log("[10] 连接失败提示");
        s1.leave();
        s3.leave();
        teacher.leave(); // 关闭课堂，端口释放
        Thread.sleep(200);
        SocketNetService late = new SocketNetService("迟到同学", "STUDENT");
        Recorder rl = new Recorder("late");
        late.addListener(rl);
        late.join("127.0.0.1", port); // 端口已无服务端，应连接失败
        await(() -> rl.state == ConnectionState.ERROR && rl.errors.size() >= 1, 6000);
        check("连接失败进入 ERROR 状态并给出可读提示",
                rl.state == ConnectionState.ERROR && rl.errors.size() >= 1);
        log("   连接失败提示: " + (rl.errors.isEmpty() ? "-" : rl.errors.get(rl.errors.size() - 1)));
        late.leave();

        log("");
        log("清理完成。");
    }

    private static void await(BooleanSupplier cond, long timeoutMs) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            if (cond.getAsBoolean()) {
                return;
            }
            Thread.sleep(20);
        }
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            pass++;
            log("  [PASS] " + name);
        } else {
            fail++;
            log("  [FAIL] " + name);
        }
    }

    private static void log(String s) {
        LOG.append(s).append('\n');
    }

    // ---------------- 测试替身 ----------------

    /** 记录远端操作（模拟 A 的画布 applyRemote 落地）与全部网络事件。 */
    static final class Recorder implements NetListener {
        final String tag;
        SocketNetService net = null;
        final FakeCanvasService canvas = new FakeCanvasService();
        volatile List<String> members = new CopyOnWriteArrayList<>();
        final List<String> errors = new CopyOnWriteArrayList<>();
        final List<String> authGrants = new CopyOnWriteArrayList<>();
        final List<String> authRevokes = new CopyOnWriteArrayList<>();
        volatile String mode = null;
        volatile int page = 0;
        volatile String identity = null;
        volatile String selfId = "";
        volatile ConnectionState state = null;

        Recorder(String tag) {
            this.tag = tag;
        }

        @Override
        public void onRemoteOperation(Operation op) {
            canvas.applyRemote(op);
        }

        @Override
        public void onAuthGrant(String studentId, long ttlMs) {
            authGrants.add(studentId + "@" + ttlMs);
        }

        @Override
        public void onAuthRevoke(String studentId) {
            authRevokes.add(studentId);
        }

        @Override
        public void onMemberList(List<String> m) {
            members = new ArrayList<>(m);
        }

        @Override
        public void onModeChange(String mode) {
            this.mode = mode;
        }

        @Override
        public void onPageChange(int page) {
            this.page = page;
        }

        @Override
        public void onError(String message) {
            errors.add(message);
        }

        @Override
        public void onConnectionState(ConnectionState s) {
            this.state = s;
        }

        @Override
        public void onSelfIdentity(String selfId, String role) {
            this.identity = selfId;
            if ("STUDENT".equals(role)) {
                this.selfId = selfId;
            }
        }

        boolean canDrawLocal() {
            return net != null && net.canDrawLocal();
        }
    }

    /** 最小 CanvasService 替身：仅记录 applyRemote 的操作序列。 */
    static final class FakeCanvasService implements CanvasService {
        private final List<Operation> applied = new CopyOnWriteArrayList<>();
        volatile boolean editable = false;

        @Override
        public void setEditable(boolean editable) {
            this.editable = editable;
        }

        @Override
        public String addImageFigure(File image, int page) {
            return image == null ? "" : image.getName();
        }

        @Override
        public void newPage() {
        }

        @Override
        public void gotoPage(int page) {
        }

        @Override
        public int pageCount() {
            return 1;
        }

        @Override
        public void applyRemote(Operation op) {
            if (op != null) {
                applied.add(op);
            }
        }

        @Override
        public void save(File f) {
        }

        @Override
        public void exportPng(File f) {
        }

        @Override
        public void addListener(CanvasListener l) {
        }

        int count() {
            return applied.size();
        }

        long lastSeq() {
            return applied.isEmpty() ? -1 : applied.get(applied.size() - 1).seq();
        }
    }
}
