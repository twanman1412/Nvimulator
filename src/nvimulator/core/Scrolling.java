package nvimulator.core;

/**
 * Viewport arithmetic for scrolling commands and screen motions. All values are 0-based buffer
 * lines: {@code first} = first visible line, {@code caret} = caret line; {@code v} = number of
 * lines on screen. Distances count visible lines, so a closed fold is one line. Results are
 * {first', caret'} or null when the command fails.
 */
public final class Scrolling {
    private Scrolling() {}

    private static int step(TextModel t, int line, int count) {
        return Motions.stepLines(t, line, count, Motions.lastLine(t));
    }

    /** C-d / C-u. */
    public static int[] halfPage(TextModel t, int v, int first, int caret, int amount, boolean down) {
        if (down) {
            int target = step(t, caret, amount);
            if (target == caret) return null;
            int lastVisible = t.foldStart(Motions.lastLine(t));
            int lastFirst = step(t, lastVisible, -(v - 1));
            return new int[] {Math.min(step(t, first, amount), lastFirst), target};
        }
        int target = step(t, caret, -amount);
        return target == caret ? null : new int[] {step(t, first, -amount), target};
    }

    /** C-e / C-y: scroll count lines, dragging the caret along only when it would leave the screen. */
    public static int[] lines(TextModel t, int v, int first, int caret, int count, boolean down) {
        if (down) {
            int f = step(t, first, count);
            return new int[] {f, Math.max(caret, f)};
        }
        int f = step(t, first, -count);
        return new int[] {f, Math.min(caret, Motions.stepLines(t, f, v - 1, t.lineCount() - 1))};
    }

    /** zt / zz / zb: first visible line that puts the caret line at the top, middle or bottom. */
    public static int position(TextModel t, int v, int caret, char where) {
        switch (where) {
            case 't': return caret;
            case 'b': return step(t, caret, -(v - 1));
            default: return step(t, caret, -((v - 1) / 2));
        }
    }

    /** H / M / L target line. */
    public static int screenLine(TextModel t, int v, int first, int count, char which) {
        int last = Motions.stepLines(t, first, v - 1, t.lineCount() - 1);
        switch (which) {
            case 'H': return Math.min(Motions.stepLines(t, first, count - 1, last), last);
            case 'L': return Math.max(step(t, last, -(count - 1)), first);
            default: {
                int below = 0;
                for (int l = first; l < last; l = t.nextVisibleLine(l)) below++;
                return Motions.stepLines(t, first, below / 2, last);
            }
        }
    }
}
