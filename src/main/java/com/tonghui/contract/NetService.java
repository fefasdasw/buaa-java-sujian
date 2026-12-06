package com.tonghui.contract;

/**
 * 网络服务（B 实现，C 调用）。第 0 步冻结契约，见立项方案 4.6⑤。
 * 教师端 host() 建课堂；学生端 join() 加入；send() 上行本机操作；
 * sendAuth() 由教师端下发点名授权；addListener() 注册回调。
 */
public interface NetService {

    /** 教师端：在本机 port 上创建课堂（Socket 服务端）。 */
    void host(int port);

    /** 学生端：加入 host:port 的课堂。 */
    void join(String host, int port);

    /** 离开课堂 / 关闭课堂。 */
    void leave();

    /** 上行一条本机画布操作（教师端 = 广播；学生端 = 提交待服务端校验）。 */
    void send(Operation op);

    /** 教师端：给某学生下发点名批注授权（有效期 ttlMs）。 */
    void sendAuth(String studentId, long ttlMs);

    /** 注册网络事件监听。 */
    void addListener(NetListener l);

    // ---------- v1.1 向后兼容扩展（默认方法，C 可选用） ----------

    /** 教师端：撤销某学生的点名授权。 */
    default void sendRevoke(String studentId) {
    }

    /** 教师端：切换"全员可画 / 仅教师可画"。 */
    default void setAllCanDraw(boolean all) {
    }

    /** 教师端：广播翻页（page 从 0 开始）。 */
    default void sendPage(int page, int totalPages) {
    }
}
