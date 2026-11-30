package nvimulator;

import java.util.ArrayList;
import java.util.List;
import javax.swing.text.Segment;

import org.gjt.sp.jedit.buffer.BufferAdapter;
import org.gjt.sp.jedit.buffer.IndentFoldHandler;
import org.gjt.sp.jedit.buffer.JEditBuffer;

/**
 * Folds by indentation like jEdit's own "indent" handler, except for blank lines. jEdit puts the
 * blank lines after a fold inside it, so a line opened below a closed fold vanished the next time
 * the fold was closed. Here a blank line has the level of the next non-blank line: blank lines
 * within a fold or right after its first line belong to it, blank lines after it do not.
 * A subclass because jEdit checks for IndentFoldHandler when opening folds to a level.
 */
public class VimIndentFoldHandler extends IndentFoldHandler {
    @Override
    public int getFoldLevel(JEditBuffer buffer, int line, Segment seg) {
        int tabSize = buffer.getTabSize();
        for (int i = line; i < buffer.getLineCount(); i++) {
            int indent = indent(buffer, i, seg, tabSize);
            if (indent >= 0) return indent;
        }
        return 0;
    }

    /** New levels of the blank lines right above {@code line}, upwards: they follow its level. */
    @Override
    public List<Integer> getPrecedingFoldLevels(JEditBuffer buffer, int line, Segment seg, int level) {
        int tabSize = buffer.getTabSize();
        List<Integer> levels = new ArrayList<>();
        for (int i = line - 1; i >= 0 && indent(buffer, i, seg, tabSize) < 0; i--) levels.add(level);
        return levels;
    }

    /**
     * Keeps blank lines up to date when lines below them are inserted or deleted. jEdit re-evaluates
     * the lines above an edit only if the level cached for the edited line changes, and after such
     * an edit the cached level can be that of another line.
     */
    static class Listener extends BufferAdapter {
        private static final int NONE = -1, SEVERAL = -2;
        /** Line edited below a blank line in the current transaction. */
        private int edited = NONE;

        @Override
        public void contentInserted(JEditBuffer buffer, int startLine, int offset, int numLines, int length) {
            edited(buffer, startLine, numLines);
        }

        @Override
        public void contentRemoved(JEditBuffer buffer, int startLine, int offset, int numLines, int length) {
            edited(buffer, startLine, numLines);
        }

        private void edited(JEditBuffer buffer, int line, int numLines) {
            if (edited != NONE) edited = SEVERAL;
            else if (numLines > 0 && line > 0 && buffer.getFoldHandler() instanceof VimIndentFoldHandler
                    && indent(buffer, line - 1, new Segment(), buffer.getTabSize()) < 0)
                edited = line;
        }

        @Override
        public void transactionComplete(JEditBuffer buffer) {
            if (edited == NONE) return;
            int line = edited;
            edited = NONE;
            // a blank line has the level of the line after it
            if (line == SEVERAL || line < buffer.getLineCount()
                    && buffer.getFoldLevel(line - 1) != buffer.getFoldLevel(line))
                buffer.invalidateCachedFoldLevels();
        }
    }

    /** Width of the leading whitespace, or -1 for a blank line. */
    private static int indent(JEditBuffer buffer, int line, Segment seg, int tabSize) {
        buffer.getLineText(line, seg);
        int width = 0;
        for (int i = 0; i < seg.count; i++) {
            char c = seg.array[seg.offset + i];
            if (c == ' ') width++;
            else if (c == '\t') width += tabSize - width % tabSize;
            else return width;
        }
        return -1;
    }
}
