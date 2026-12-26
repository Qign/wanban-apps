package tv.wanban.apps.hextris;

final class InputState {
    boolean left;
    boolean right;
    boolean confirm;

    void clear() {
        left = right = confirm = false;
    }
}