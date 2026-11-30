package nvimulator.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Fold commands and motions, worked out from {@link TextModel#foldLevel}. A fold is named by its
 * first line (its header): a line followed by a deeper one.
 */
final class Folds {
    private Folds() {}

    // ---- structure

    private static boolean isHeader(TextModel t, int line) {
        return line + 1 < t.lineCount() && t.foldLevel(line + 1) > t.foldLevel(line);
    }

    private static boolean closed(TextModel t, int line) {
        return t.foldEnd(line) > t.foldStart(line);
    }

    /** Header of the fold around the one line is in or starts, or -1. */
    private static int parent(TextModel t, int line) {
        int level = t.foldLevel(line);
        if (level <= 0) return -1;
        for (int i = line - 1; i >= 0; i--)
            if (t.foldLevel(i) < level) return t.lineVisible(i) ? i : -1;
        return -1;
    }

    /** Header of the innermost fold line is in or starts, or -1. */
    private static int foldAt(TextModel t, int line) {
        return isHeader(t, line) ? line : parent(t, line);
    }

    private static int end(TextModel t, int header) {
        int end = header;
        while (end + 1 < t.lineCount() && t.foldLevel(end + 1) > t.foldLevel(header)) end++;
        return end;
    }

    // ---- commands on the fold at a visible line; false when there is none

    static boolean open(Editor ed, int line) {
        if (closed(ed, line)) ed.openFold(ed.foldStart(line), false);
        else return foldAt(ed, line) >= 0;
        return true;
    }

    static boolean openFully(Editor ed, int line) {
        int fold = closed(ed, line) ? ed.foldStart(line) : foldAt(ed, line);
        if (fold >= 0) ed.openFold(fold, true);
        return fold >= 0;
    }

    /** Closes the innermost open fold; on a closed one, the fold around it (if any). */
    static boolean close(Editor ed, int line) {
        boolean closed = closed(ed, line);
        int fold = closed ? parent(ed, ed.foldStart(line)) : foldAt(ed, line);
        if (fold >= 0) close(ed, line, fold);
        return closed || fold >= 0;
    }

    static boolean closeFully(Editor ed, int line) {
        int fold = foldAt(ed, line);
        if (fold < 0) return closed(ed, line);
        for (int p = parent(ed, fold); p >= 0; p = parent(ed, p)) fold = p;
        if (!(closed(ed, fold) && ed.foldStart(fold) == fold)) close(ed, line, fold);
        return true;
    }

    private static void close(Editor ed, int line, int fold) {
        // not on a line that gets hidden: the host would open the fold again
        int caretLine = ed.lineOfOffset(ed.caret());
        if (caretLine > fold && caretLine <= end(ed, fold))
            ed.setCaret(Motions.atColumn(ed, fold, Motions.column(ed, ed.caret())));
        ed.closeFold(fold);
    }

    // ---- zm / zr

    /** Visible headers with their nesting depth: {line, depth}. */
    private static List<int[]> visibleHeaders(Editor ed) {
        List<int[]> out = new ArrayList<>();
        java.util.ArrayDeque<Integer> around = new java.util.ArrayDeque<>();
        int n = ed.lineCount();
        for (int i = 0; i + 1 < n; i++) {
            int level = ed.foldLevel(i);
            while (!around.isEmpty() && around.peek() >= level) around.pop();
            if (ed.foldLevel(i + 1) <= level) continue;
            if (ed.lineVisible(i)) out.add(new int[] {i, around.size()});
            around.push(level);
        }
        return out;
    }

    /** zm: closes the deepest open folds. */
    static void closeLevel(Editor ed) {
        List<int[]> open = visibleHeaders(ed);
        open.removeIf(h -> closed(ed, h[0]));
        int deepest = open.stream().mapToInt(h -> h[1]).max().orElse(-1);
        if (deepest == 0) {
            ed.closeAllFolds();
            return;
        }
        for (int[] h : open) if (h[1] == deepest) close(ed, h[0], h[0]);
    }

    /** zr: opens the outermost closed folds. */
    static void openLevel(Editor ed) {
        List<int[]> closed = visibleHeaders(ed);
        closed.removeIf(h -> !closed(ed, h[0]));
        int outermost = closed.stream().mapToInt(h -> h[1]).min().orElse(-1);
        for (int[] h : closed) if (h[1] == outermost) ed.openFold(h[0], false);
    }

    // ---- motions: target line, or -1

    /** zj: start of the next fold. */
    static int next(TextModel t, int line) {
        for (int i = t.nextVisibleLine(line); i >= 0; i = t.nextVisibleLine(i))
            if (isHeader(t, i)) return i;
        return -1;
    }

    /** zk: end of the previous fold (its first line if that is closed). */
    static int previous(TextModel t, int line) {
        for (int i = t.prevVisibleLine(line); i >= 0; i = t.prevVisibleLine(i)) {
            int last = t.foldEnd(i);
            if (last + 1 < t.lineCount() && t.foldLevel(last) > t.foldLevel(last + 1)) return i;
        }
        return -1;
    }

    /** [z: start of the open fold, or of the one around it when already there. */
    static int start(TextModel t, int line) {
        return parent(t, t.foldStart(line));
    }

    /** ]z: end of the open fold, or of the one around it when already there. */
    static int endOfOpen(TextModel t, int line) {
        int start = t.foldStart(line), last = t.foldEnd(line);
        int fold = closed(t, line) ? parent(t, start) : foldAt(t, line);
        for (; fold >= 0; fold = parent(t, fold)) {
            int end = end(t, fold);
            if (end > last) return t.foldStart(end);
        }
        return -1;
    }
}
