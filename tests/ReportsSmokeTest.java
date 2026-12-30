package dev.inkremote.mouse;

import java.util.ArrayList;
import java.util.List;

public final class ReportsSmokeTest {
    private static final class Frame {
        final int id;
        final byte[] data;
        Frame(int id, byte[] data) { this.id = id; this.data = data; }
    }

    public static void main(String[] args) {
        List<Frame> frames = new ArrayList<>();
        Reports reports = new Reports((id, data) -> frames.add(new Frame(id, data)));
        reports.move(10.5, -4.25);
        reports.button(1, true);
        reports.button(1, false);
        reports.game(1, 10, -20, 30, -40, 50, 60);

        check(frames.size() >= 4, "expected mouse and game reports");
        check(frames.get(0).id == 1, "mouse report id");
        check(frames.get(0).data.length == 5, "mouse report length");
        check(frames.get(frames.size() - 1).id == 2, "gamepad report id");
        check(frames.get(frames.size() - 1).data.length == 8, "gamepad report length");
        reports.reset();
        System.out.println("ReportsSmokeTest: PASS");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
