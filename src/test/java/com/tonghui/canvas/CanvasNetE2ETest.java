package com.tonghui.canvas;

import com.tonghui.contract.NetListener;
import com.tonghui.contract.Operation;
import com.tonghui.net.SocketNetService;
import org.jhotdraw.draw.Figure;

import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * A + B 真实 Socket 端到端自测（不依赖 JUnit）。
 *
 * <p>教师端和学生端各持有一个 {@link TeachingCanvas}，通过
 * {@link CanvasNetBridge} 接到 {@link SocketNetService}，验证本地画布操作
 * 能经网络落到另一端画布。</p>
 */
public final class CanvasNetE2ETest {

    private static final long JOIN_TIMEOUT_MS = 5000;
    private static final long SYNC_TIMEOUT_MS = 5000;

    private CanvasNetE2ETest() {
    }

    public static void main(String[] args) throws Exception {
        SocketNetService teacherNet = new SocketNetService("教师", "TEACHER");
        CanvasNetBridge teacherBridge = null;
        SocketNetService studentNet = null;
        CanvasNetBridge studentBridge = null;
        try {
            teacherNet.host(0);
            int port = teacherNet.hostPort();
            check(port > 0, "host(0) 应返回系统分配端口");

            TeachingCanvas[] teacher = new TeachingCanvas[1];
            TeachingCanvas[] student = new TeachingCanvas[1];
            call(() -> {
                teacher[0] = new TeachingCanvas();
                student[0] = new TeachingCanvas();
                student[0].setEditable(false);
                return null;
            });

            teacherBridge = CanvasNetBridge.connect(teacher[0], teacherNet);
            studentNet = new SocketNetService("学生", "STUDENT");
            studentBridge = CanvasNetBridge.connect(student[0], studentNet);

            CountDownLatch joined = new CountDownLatch(1);
            teacherNet.addListener(new MemberWaiter(joined));
            studentNet.join("127.0.0.1", port);
            check(joined.await(JOIN_TIMEOUT_MS, TimeUnit.MILLISECONDS),
                    "学生未在超时时间内加入课堂");

            call(() -> teacher[0].addRectangle(50, 50, 200, 100));
            await(() -> count(student[0]) == 1, "新增图形未同步到学生端");
            check(call(() -> count(teacher[0]) == 1), "教师端不应因广播回声重复添加");
            check(call(() -> !student[0].isEditable()), "学生端应保持只读");

            call(() -> teacher[0].addEllipse(300, 50, 120, 80));
            await(() -> count(student[0]) == 2, "第二个图形未同步到学生端");
            call(() -> {
                Figure rectangle = teacher[0].getDrawingView().getDrawing()
                        .getFiguresFrontToBack().stream()
                        .filter(f -> f instanceof TeachingRectangle)
                        .findFirst()
                        .orElseThrow();
                teacher[0].getDrawingView().clearSelection();
                teacher[0].getDrawingView().addToSelection(rectangle);
                teacher[0].bringSelectionToFront();
                return null;
            });
            await(() -> topIsRectangle(student[0]), "图层置顶未同步到学生端");

            call(() -> {
                teacher[0].selectAll();
                teacher[0].rotateSelection(30);
                return null;
            });
            await(() -> Math.abs(rotation(student[0]) - 30) < 0.05,
                    "旋转角未同步到学生端");

            call(() -> {
                teacher[0].selectAll();
                teacher[0].deleteSelection();
                return null;
            });
            await(() -> count(student[0]) == 0, "删除操作未同步到学生端");

            System.out.println("PASS: A+B 真实 Socket 端到端同步（新增/图层/旋转/删除）");
        } finally {
            if (studentBridge != null) {
                studentBridge.close();
            }
            if (teacherBridge != null) {
                teacherBridge.close();
            }
            if (studentNet != null) {
                studentNet.leave();
            }
            teacherNet.leave();
        }
    }

    private static int count(TeachingCanvas canvas) {
        return canvas.getDrawingView().getDrawing().getFiguresFrontToBack().size();
    }

    private static double rotation(TeachingCanvas canvas) {
        Figure figure = canvas.getDrawingView().getDrawing()
                .getFiguresFrontToBack().get(0);
        return Math.toDegrees(((RotatableFigure) figure).getRotationRadians());
    }

    private static boolean topIsRectangle(TeachingCanvas canvas) {
        return canvas.getDrawingView().getDrawing()
                .getFiguresFrontToBack().get(0) instanceof TeachingRectangle;
    }

    private static <T> T call(ThrowingSupplier<T> action) throws Exception {
        Object[] result = new Object[1];
        Throwable[] failure = new Throwable[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                result[0] = action.get();
            } catch (Throwable t) {
                failure[0] = t;
            }
        });
        if (failure[0] != null) {
            throw new RuntimeException(failure[0]);
        }
        @SuppressWarnings("unchecked")
        T value = (T) result[0];
        return value;
    }

    private static void await(BooleanSupplier condition, String message) throws Exception {
        long deadline = System.currentTimeMillis() + SYNC_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            if (call(condition::getAsBoolean)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError(message);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class MemberWaiter implements NetListener {

        private final CountDownLatch joined;

        private MemberWaiter(CountDownLatch joined) {
            this.joined = joined;
        }

        @Override
        public void onRemoteOperation(Operation op) {
        }

        @Override
        public void onAuthGrant(String studentId, long ttlMs) {
        }

        @Override
        public void onMemberList(List<String> members) {
            if (members != null && members.size() >= 2) {
                joined.countDown();
            }
        }

        @Override
        public void onModeChange(String mode) {
        }
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }
}
