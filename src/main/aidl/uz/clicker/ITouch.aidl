package uz.clicker;
interface ITouch {
    String start(String path) = 1;
    boolean send(String line) = 2;
    void destroy() = 16777114;
}
