package nvimulator.core;

/**
 * Read-only line/offset view of a text buffer.
 * Lines are separated by '\n'. {@link #lineEnd(int)} is the offset of the
 * terminating '\n', or {@link #length()} for the last line.
 */
public interface TextModel {
    int length();
    char charAt(int offset);
    int lineCount();
    /** Line containing offset; {@code lineOfOffset(length())} is the last line. */
    int lineOfOffset(int offset);
    int lineStart(int line);
    int lineEnd(int line);

    // ---- closed folds: a visible first line followed by hidden lines. No folds by default.

    /** First line of the closed fold containing line, or line itself. */
    default int foldStart(int line) { return line; }
    /** Last line of the closed fold containing line, or line itself. */
    default int foldEnd(int line) { return line; }

    /** Nesting level of a line's text; a line followed by a deeper one starts a fold. */
    default int foldLevel(int line) { return 0; }
    default boolean lineVisible(int line) { return foldStart(line) == line; }

    /** The next line that is not hidden, or -1. */
    default int nextVisibleLine(int line) {
        int next = foldEnd(line) + 1;
        return next < lineCount() ? next : -1;
    }

    /** The previous line that is not hidden, or -1. */
    default int prevVisibleLine(int line) {
        int start = foldStart(line);
        return start > 0 ? foldStart(start - 1) : -1;
    }
}
