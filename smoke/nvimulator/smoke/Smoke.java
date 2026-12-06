package nvimulator.smoke;

import java.awt.event.KeyEvent;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Timer;

import org.gjt.sp.jedit.Buffer;
import org.gjt.sp.jedit.Registers;
import org.gjt.sp.jedit.View;
import org.gjt.sp.jedit.jEdit;
import org.gjt.sp.jedit.textarea.JEditTextArea;

import nvimulator.NvimulatorUtilities;

/**
 * End-to-end smoke test inside a real jEdit: feeds synthetic key events through the view's
 * input handler and compares buffer text + caret ("|" marks the caret, as in the unit tests).
 * Started by scripts/smoke.sh via jEdit's -run option; writes results to $NVIMULATOR_SMOKE_OUT.
 */
public class Smoke {
    static final String LONG = "|" + longText();

    static String longText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 200; i++) sb.append(i == 0 ? "" : "\n").append("line ").append(i);
        return sb.toString();
    }

    /** {before, keys, after} */
    static final String[][] CASES = {
        // Task 3: engine motions and legacy replay
        {"|a\nb\nc\nd\ne\nf", "5j", "a\nb\nc\nd\ne\n|f"},
        {"ab|c", "0", "|abc"},
        {"a|bc", "$", "ab|c"},
        {"|a\nb\nc", "3G", "a\nb\n|c"},
        {"a\nb\n|c", "gg", "|a\nb\nc"},
        {"|abc", "ix<Esc>", "|xabc"},
        // Task 4: word / paragraph motions
        {"|foo.bar baz", "3w", "foo.bar |baz"},
        {"foo ba|r", "b", "foo |bar"},
        {"|foo bar", "ee", "foo ba|r"},
        {"|a\nb\n\nc", "}", "a\nb\n|\nc"},
        // Task 5: find / % / marks
        {"|a,b,c,d", "f,;", "a,b|,c,d"},
        {"|(a [b] c)", "%", "(a [b] c|)"},
        {"ab|c\nd", "majmb`a", "ab|c\nd"},
        // Task 6: operators
        {"foo |bar baz", "dw", "foo |baz"},
        {"foo |bar baz", "cwxy<Esc>", "foo x|y baz"},
        {"|a\nb\nc\nd", "2dd", "|c\nd"},
        {"|a b c d e f g", "2d3w", "|g"},
        {"foo(|bar)", "dt)", "foo(|)"},
        {"ab|c", "x", "a|b"},
        {"a|bc def", "D", "|a"},
        {"|a\nb\nc\nd", "x3ddu", "\nb\nc\n|d"}, // one undo unit; caret placement is jEdit undo behaviour
        {"a\n|b\nc", "dj", "|a"},
        // Task 7: text objects
        {"x = \"he|llo\" y", "ca\"z<Esc>", "x = |zy"},
        {"a[1, |2] b", "da[", "a| b"},
        {"foo b|ar baz", "ciwqq<Esc>", "foo q|q baz"},
        {"<a><b>|x</b></a>", "dit", "<a><b>|</b></a>"},
        {"f(a, |b)", "di(", "f(|)"},
        // Task 8: case / shift / join / increment / replace
        {"a |bc d", "gUiw", "a |BC d"},
        {"|ab", "~", "A|b"},
        {"|a\n  b", "J", "a| b"},
        {"x |9 y", "<C-a>", "x 1|0 y"},
        {"|abc", "2rx", "x|xc"},
        // Task 9: visual modes
        {"|foo bar", "vlld", "| bar"},
        {"foo b|ar baz", "viwd", "foo | baz"},
        {"|a\nb\nc", "Vjd", "|c"},
        {"|abc", "vl~", "|ABc"},
        {"a|bcd", "vllohd", "|"},
        {"|abc", "vl<Esc>gvd", "|c"},
        {"|ab\ncd\nef", "<C-v>jld", "\n|\nef"}, // block delete; caret placed by jEdit
        {"|ab\ncd", "<C-v>jIx<Esc>", "|xab\nxcd"}, // legacy block insert still works
        {"|ab\ncd", "ylvlp", "|a\ncd"}, // legacy visual paste still works
        // Task 10: scrolling (window-height independent round trips)
        {LONG, "<C-d><C-u>", LONG},
        {LONG, "<C-d><C-d><C-u><C-u>", LONG},
        {LONG, "LH", LONG},
        {LONG, "zzzt5j<C-e><C-y>5k", LONG},
        // Task 11: insert commands and dot repeat
        {"|foo foo", "cwbar<Esc>w.", "bar ba|r"},
        {"|a\nb", "Ax<Esc>j.", "ax\nb|x"},
        {"|a", "3ix<Esc>", "xx|xa"},
        {"|a\nb", "ox<Esc>.", "a\nx\n|x\nb"},
        {"|a b c d", "dw.", "|c d"},
        {"|foo foo", "cwbar<Esc>w.u", "bar fo|o"}, // . is one undo unit; caret placed by jEdit undo
        {"a|bc", "Cxy<Esc>", "ax|y"},
        {"foo |bar", "cwxy<Esc>", "foo x|y"},
        {"  |ab\nc", "ccx<Esc>", "  |x\nc"},
        // Task 12: * # and n/N direction
        {"|foo bar foo baz foo", "*", "foo bar |foo baz foo"},
        {"|foo bar foo baz foo", "*n", "foo bar foo baz |foo"},
        {"foo bar foo baz |foo", "#", "foo bar |foo baz foo"},
        {"foo bar foo baz |foo", "#n", "|foo bar foo baz foo"},
        {"foo bar foo baz |foo", "#N", "foo bar foo baz |foo"},
        {"|foo foobar foo", "g*", "foo |foobar foo"},
        // Task 13: insert-mode C-w / C-u / C-o
        {"|", "ifoo bar<C-w><Esc>", "foo| "},
        {"|", "i  foo<C-u>x<Esc>", "  |x"},
        {"|foo", "A<C-o>0x<Esc>", "|xfoo"},
        {"|abc", "i<C-o>$x<Esc>", "abc|x"},
        // Task 14: ex ranges and :s
        {"|foo foo\nfoo", "<ex>%s/foo/bar/g", "bar bar\n|bar"},
        {"|foo foo\nfoo", "<ex>s/foo/bar/", "|bar foo\nfoo"},
        {"|ab\nab\nab", "jVj<Esc><ex>'<,'>s/\\(a\\)b/\\1x/", "ab\nax\n|ax"},
        {"|a\nb\nc", "<ex>3", "a\nb\n|c"},
        {"|a\nb\nc", "<ex>noh", "|a\nb\nc"},
        {"|aaa", "<ex>s/a/b/g", "|bbb"},
        {"|abc", "<ex>s/zzz/y/", "|abc"},
        // final review fixes
        {"|abcd\nefgh", "lll<C-v>jhhhd", "\n"},
        {"|ab cd", "ciwxy<Esc>u", "ab cd"},
        {"|a", "ofoo<Esc>u", "a"},
        {"|a", "3ix<Esc>u", "a"},
        {"|abc", "i<Esc>", "|abc"},
        {"a\n|b", "O<Esc>", "a\n|\nb"},
        {"|abc", "i<C-o>qx<Esc>", "|xabc"},
        {"|abc", "<ex>s/a/b/gc", "|abc"},
        {"|ab\ncd", "v$d", "|cd"},
        {"a\n|b\n", "dG", "|a\n"},
        {"|a\nb\nc", "5j", "a\nb\n|c"},
        {"|ab\ncd", "<ro>dd", "|ab\ncd"},
        {"|ab\ncd", "<ro>ix<Esc>", "|ab\ncd"},
        // legacy replay (p/P are still legacy; legacy paste does not move the caret)
        {"|abc\nx", "yyp", "|abc\nabc\nx"},
        {"|abc\nx", "Y3p", "|abc\nabc\nabc\nabc\nx"},
        {"|abc\nx", "yy3p", "|abc\nabc\nabc\nabc\nx"},
        {"|abc", "<C-w>v<C-w>o0", "|abc"},
        // undo/redo must not bring back the selection jEdit remembers (see runCase)
        {"a|bcd", "vld", "a|d"},
        {"a|bcd", "vldu", "abcd"},
        {"a|bcd", "vldu<C-r>", "ad"},
        {"a|bcd", "vld<menu-undo>", "abcd"},
        {"a|bcd", "vld<C-z>", "abcd"},
        {"|a\nb\nc", "Vjdu", "a\nb\nc"},
        {"|ab\ncd", "<C-v>jdu", "ab\ncd"},
        {"a|bcd", "vl~u", "abcd"},
        {"a|bcd", "vldu0x", "|bcd"},
        {"a|bcd", "vldu0iX<C-w><Esc>", "|abcd"},
        // Esc drops a selection made outside the engine (e.g. with the mouse)
        {"|abcd", "<select><Esc>", "|abcd"},
        // closed folds count as one line: <fold1> closes the fold headed by line 1 (0-based)
        {"|a\nb\n  c\n  d\ne\nf", "<fold1>j", "a\n|b\n  c\n  d\ne\nf [hidden 2 3]"},
        {"|a\nb\n  c\n  d\ne\nf", "<fold1>jj", "a\nb\n  c\n  d\n|e\nf [hidden 2 3]"},
        {"|a\nb\n  c\n  d\ne\nf", "<fold1>3jk", "a\nb\n  c\n  d\n|e\nf [hidden 2 3]"},
        {"a\nb\n  c\n  d\n|e\nf", "<fold1>k", "a\n|b\n  c\n  d\ne\nf [hidden 2 3]"},
        {"a\n|b\n  c\n  d", "<fold1>j", "a\n|b\n  c\n  d [hidden 2 3]"},
        {"|a\nb\n  c\n  d", "<fold1>G", "a\n|b\n  c\n  d [hidden 2 3]"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>dd", "a\n|e\nf"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>ddu", "a\nb\n  c\n  d\ne\nf"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>dj", "a\n|f"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>Vd", "a\n|e\nf"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>V<Esc>", "a\n|b\n  c\n  d\ne\nf [hidden 2 3]"},
        {"|a\nb\n  c\n  d\ne\nf", "<fold1>Vjd", "|e\nf"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>yyjP", "a\nb\n  c\n  d\nb\n  c\n  d\ne\nf [hidden 2 3]"},
        {"|a\nb\n  c\n  d\ne\nf", "<fold1>yyjp", "a\n|b\n  c\n  d\na\ne\nf [hidden 2 3]"},
        {"|a\nb\n  c\n  d\ne\nf", "<fold1>yyjP", "a\na\n|b\n  c\n  d\ne\nf"}, // jEdit opens a fold whose first line is split
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>o<Esc>", "a\nb\n  c\n  d\n|\ne\nf [hidden 2 3]"},
        {"a\n|b\n  c\n  d", "<fold1>o<Esc>", "a\nb\n  c\n  d\n|"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1><C-e><C-y>", "a\n|b\n  c\n  d\ne\nf [hidden 2 3]"},
        {"|a\nb\n  c\n  d\ne\nf", "<fold1>L", "a\nb\n  c\n  d\ne\n|f [hidden 2 3]"},
        {"|a\nb\n  c\n  d\ne\nf", "<fold1><C-d><C-u>", "|a\nb\n  c\n  d\ne\nf [hidden 2 3]"},
        {"a\n|b\nc\nd\ne\nf", "<narrow1-2>jj", "a\nb\n|c\nd\ne\nf [hidden 0 3 4 5]"},
        {"a\nb\n|c\nd\ne\nf", "<narrow1-2>yyP", "a\nb\nc\nc\nd\ne\nf [hidden 0 4 5 6]"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>>>", "a\n\tb\n\t  c\n\t  d\ne\nf", "shift"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>gUU", "a\nB\n  C\n  D\ne\nf", "text"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>VJ", "a\nb c d\ne\nf", "text"},
        {"a\n|b\n  b\n  b\nb\nb", "<fold1>V<Esc><ex>'<,'>s/b/x/", "a\nx\n  x\n  x\nb\nb", "text"},
        {"a\n|b\n  c\nd\ne\nf", "<fold1>dd.", "a\n|e\nf"},
        {"a\nb\n|c\nd\ne\nf", "<narrow1-2>dd", "a\nb\nd\ne\nf", "text"},
        {"a\nb\n|c\nd\ne\nf", "<narrow1-2>gUU", "a\nb\n|C\nd\ne\nf [hidden 0 3 4 5]"},
        // blank lines after an indent fold are not part of it
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>o<Esc>kzozf", "a\n|b\n  c\n  d\n\ne\nf [hidden 2 3]"},
        {"a\n|b\n  c\n  d\ne\nf", "<fold1>jO<Esc>kzozf", "a\n|b\n  c\n  d\n\ne\nf [hidden 2 3]"},
        {"x\n  |b\n    c\n  e\nf", "<fold1>o<Esc>kzozf", "x\n | b\n    c\n  \n  e\nf [hidden 2]"},
        {"a\n|b\n  c", "<fold1>o<Esc>ggjzf", "a\n|b\n  c\n [hidden 2]"},
        {"a\n|b\n  c\n\n\ne", "<fold1>0", "a\n|b\n  c\n\n\ne [hidden 2]"},
        {"a\n|b\n  c\n\n  d\n\ne", "<fold1>0", "a\n|b\n  c\n\n  d\n\ne [hidden 2 3 4]"},
        {"a\n|b\n\n  c\ne", "<fold1>0", "a\n|b\n\n  c\ne [hidden 2 3]"},
        // ... also when an edit changes what follows the blank line
        {"a\n|b\n  c\n\n  d\ne", "<fold1>zo5Gddggjzf", "a\n|b\n  c\n\ne [hidden 2]"},
        {"a\n|b\n  c\n\ne", "<fold1>zo3Gyyjpggjzf", "a\n|b\n  c\n\n  c\ne [hidden 2 3 4]"},
        {"a\n|b\n  c\n\n  d\ne", "<fold1>zo5GddukkggjzfV<Esc>", "a\n|b\n  c\n\n  d\ne [hidden 2 3 4]"},
        // zc closes the fold the caret is on or in, and leaves the caret on its first line
        {"a\n|b\n  c\n  d\ne", "<fold1>zozc", "a\n|b\n  c\n  d\ne [hidden 2 3]"},
        {"a\n|b\n  c\n  d\ne", "<fold1>zojzc", "a\n|b\n  c\n  d\ne [hidden 2 3]"},
        {"a\n|b\n  c\n  d\ne", "<fold1>zojjzc", "a\n|b\n  c\n  d\ne [hidden 2 3]"},
        {"a\n|b\n  c\n    d\n  e\nf", "<fold1>zRjjzc", "a\nb\n|  c\n    d\n  e\nf [hidden 3]"},
        {"a\n|b\n  c\n  d\ne", "<fold1>zojzczo", "a\n|b\n  c\n  d\ne"},
        {"a\n|b\n  c\n  d\ne", "<fold1>zojzcj", "a\nb\n  c\n  d\n|e [hidden 2 3]"},
        {"a\n|b\n  c\n  d\ne", "<fold1>zojzcdd", "a\n|e"},
        // Vim fold commands and motions
        {"a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zM", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 2 3 4 5 6 9]"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>zM", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 2 3 4 5 6 9]"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>zMzR", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>zm", "a\nb\n  c\n|  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 4 5]"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>zmzm", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 2 3 4 5 6 9]"},
        {"a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zMzr", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 4 5]"},
        {"a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zMzrzr", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk"},
        {"a\nb\n  c\n|  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zc", "a\nb\n  c\n|  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 4 5]"},
        {"a\nb\n  c\n  d\n|    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zczc", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 2 3 4 5 6]"},
        {"a\nb\n  c\n  d\n    e\n    f\n  g\nh\n|i\n  j\nk", "<folds>zczc", "a\nb\n  c\n  d\n    e\n    f\n  g\nh\n|i\n  j\nk [hidden 9]"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>zC", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 2 3 4 5 6]"},
        {"a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zczo", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 4 5]"},
        {"a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zczO", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>za", "a\nb\n  c\n|  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 4 5]"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>zaza", "a\nb\n  c\n|  d\n    e\n    f\n  g\nh\ni\n  j\nk"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>zAzA", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk"},
        {"a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>VGzc", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk [hidden 2 3 4 5 6 9]"},
        {"|a\nb\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zj", "a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk"},
        {"|a\nb\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>3zj", "a\nb\n  c\n  d\n    e\n    f\n  g\nh\n|i\n  j\nk"},
        {"a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>zczj", "a\nb\n  c\n  d\n    e\n    f\n  g\nh\n|i\n  j\nk [hidden 2 3 4 5 6]"},
        {"a\nb\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\n|k", "<folds>zk", "a\nb\n  c\n  d\n    e\n    f\n  g\nh\ni\n|  j\nk"},
        {"a\nb\n  c\n  d\n    e\n    f\n  g\nh\n|i\n  j\nk", "<folds>zk", "a\nb\n  c\n  d\n    e\n    f\n|  g\nh\ni\n  j\nk"},
        {"a\nb\n  c\n  d\n    e\n|    f\n  g\nh\ni\n  j\nk", "<folds>[z", "a\nb\n  c\n|  d\n    e\n    f\n  g\nh\ni\n  j\nk"},
        {"a\n|b\n  c\n  d\n    e\n    f\n  g\nh\ni\n  j\nk", "<folds>]z", "a\nb\n  c\n  d\n    e\n    f\n|  g\nh\ni\n  j\nk"},
        {"a\nb\n  c\n  d\n|    e\n    f\n  g\nh\ni\n  j\nk", "<folds>2]z", "a\nb\n  c\n  d\n    e\n    f\n|  g\nh\ni\n  j\nk"},
        {"a\n|b\n  c\n  d\ne", "<fold1>zczojddzkzc", "a\n|b\n  d\ne [hidden 2]"},
        // jEdit itself treats indent folds specially when opening to a level
        {"|a\n    b\n        c\nd", "<fold0><expand2>", "|a\n    b\n        c\nd [hidden 2]"},
    };

    public static void start() {
        Timer t = new Timer(500, null);
        t.addActionListener(e -> {
            View view = jEdit.getActiveView();
            if (view == null || !NvimulatorUtilities.checkEmulation(view)) return;
            t.stop();
            String out = System.getenv("NVIMULATOR_SMOKE_OUT");
            StringBuilder report = new StringBuilder();
            int failed = 0;
            for (String[] c : CASES) {
                String result;
                try {
                    result = runCase(view, c[0], c[1]);
                } catch (Throwable ex) {
                    result = "threw " + ex;
                }
                // an expectation without '|' compares the text only (caret placed by jEdit, e.g. undo)
                boolean ok = c[2].indexOf('|') >= 0 ? result.equals(c[2]) : result.replace("|", "").equals(c[2]);
                // a fourth element: compare the text only, ignoring caret and fold state
                if (c.length > 3) ok = result.replace("|", "").replaceAll(" \\[hidden.*", "").equals(c[2]);
                if (!ok) failed++;
                report.append(ok ? "PASS " : "FAIL ").append(show(c[0])).append(" ").append(show(c[1]))
                      .append(ok ? "" : " expected <" + show(c[2]) + "> got <" + show(result) + ">").append('\n');
            }
            int total = CASES.length + 2;
            String redraw;
            try {
                redraw = insertEditRedrawsImmediately(view);
            } catch (Throwable ex) {
                redraw = "threw " + ex;
            }
            if (redraw != null) failed++;
            report.append(redraw == null ? "PASS " : "FAIL ").append("insert-mode edits redraw immediately")
                  .append(redraw == null ? "" : ": " + redraw).append('\n');
            String switched;
            try {
                switched = bufferSwitchInInsertLeavesNoEditOpen(view);
            } catch (Throwable ex) {
                switched = "threw " + ex;
            }
            if (switched != null) failed++;
            report.append(switched == null ? "PASS " : "FAIL ")
                  .append("a buffer switch in insert mode leaves no compound edit open")
                  .append(switched == null ? "" : ": " + switched).append('\n');
            report.append(total - failed).append(" passed, ").append(failed).append(" failed\n");
            try (FileWriter w = new FileWriter(out)) {
                w.write(report.toString());
            } catch (IOException ex) {
                ex.printStackTrace();
            }
            view.getBuffer().setDirty(false);
            jEdit.exit(view, false);
        });
        t.start();
    }

    static String runCase(View view, String before, String keys) {
        Buffer buffer = view.getBuffer();
        JEditTextArea ta = view.getTextArea();
        NvimulatorUtilities.setCommandMode(view);
        int caret = before.indexOf('|');
        String text = before.substring(0, caret) + before.substring(caret + 1);
        buffer.setFoldHandler(org.gjt.sp.jedit.buffer.FoldHandler.getFoldHandler(
                keys.startsWith("<fold") ? "indent" : "none"));
        buffer.remove(0, buffer.getLength());
        buffer.insert(0, text);
        ta.setCaretPosition(caret);
        boolean readOnly = keys.startsWith("<ro>");
        if (readOnly) keys = keys.substring(4);
        String ex = null;
        int exAt = keys.indexOf("<ex>");
        if (exAt >= 0) {
            ex = keys.substring(exAt + 4);
            keys = keys.substring(0, exAt);
        }
        buffer.setReadOnly(readOnly);
        try {
            for (String tok : tokenize(keys)) send(view, ta, tok);
        } finally {
            buffer.setReadOnly(false);
        }
        if (ex != null) {
            try {
                nvimulator.ex.ExInterpreter.eval(view, ex);
            } catch (nvimulator.ex.BadExCommandException e) {
                return "bad ex command";
            }
        }
        int c = ta.getCaretPosition();
        String now = buffer.getText(0, buffer.getLength());
        // normal mode never has a selection; a leftover one makes any case fail
        boolean stray = NvimulatorUtilities.getMode(view) == nvimulator.NvimulatorConstants.COMMAND
                && ta.getSelectionCount() > 0;
        StringBuilder hidden = new StringBuilder();
        for (int i = 0; i < buffer.getLineCount(); i++)
            if (!ta.getDisplayManager().isLineVisible(i)) hidden.append(' ').append(i);
        ta.getDisplayManager().expandAllFolds(); // also ends narrowing
        return now.substring(0, c) + "|" + now.substring(c) + (stray ? " [stray selection]" : "")
                + (hidden.length() > 0 ? " [hidden" + hidden + "]" : "");
    }

    /**
     * An insert entered through the engine keeps a compound edit open (one undo unit), and jEdit
     * defers repaints and caret updates until a transaction completes. Edits made in insert mode
     * must still reach the screen right away, i.e. leave no caret update queued in the text area.
     * Returns null on success, else what went wrong.
     */
    static String insertEditRedrawsImmediately(View view) throws ReflectiveOperationException {
        Buffer buffer = view.getBuffer();
        JEditTextArea ta = view.getTextArea();
        NvimulatorUtilities.setCommandMode(view);
        buffer.remove(0, buffer.getLength());
        buffer.insert(0, "foo bar");
        ta.setCaretPosition(0);
        java.lang.reflect.Field queued =
                org.gjt.sp.jedit.textarea.TextArea.class.getDeclaredField("queuedCaretUpdate");
        queued.setAccessible(true);
        try {
            send(view, ta, "A");
            send(view, ta, "<C-w>");
            if (!buffer.getText(0, buffer.getLength()).equals("foo ")) return "C-w did not edit";
            if (!buffer.insideCompoundEdit()) return "no compound edit open (test premise)";
            if (queued.getBoolean(ta)) return "caret update still queued after the edit";
            return null;
        } finally {
            send(view, ta, "<Esc>");
        }
    }

    /**
     * Opening another buffer while an insert keeps its compound edit open: jEdit moves the open
     * compound edit to the new buffer. Leaving insert mode must close it there, or that buffer
     * (and any buffer the edit pane shows after it, e.g. after :q!) defers caret updates forever.
     * Returns null on success, else what went wrong.
     */
    static String bufferSwitchInInsertLeavesNoEditOpen(View view) {
        Buffer first = view.getBuffer();
        NvimulatorUtilities.setCommandMode(view);
        send(view, view.getTextArea(), "i");
        if (!first.insideCompoundEdit()) return "no compound edit open (test premise)";
        Buffer other = jEdit.newFile(view);
        try {
            if (view.getBuffer() != other) return "new buffer not shown (test premise)";
            send(view, view.getTextArea(), "x");
            send(view, view.getTextArea(), "<Esc>");
            if (other.insideCompoundEdit()) return "new buffer still inside a compound edit after Esc";
            if (first.insideCompoundEdit()) return "first buffer still inside a compound edit after Esc";
            other.setDirty(false);
            jEdit._closeBuffer(view, other, true); // what :q! runs
            if (view.getBuffer() != first) return "first buffer not shown after closing (test premise)";
            if (first.insideCompoundEdit()) return "first buffer inside a compound edit after :q!";
            return null;
        } finally {
            if (!other.isClosed()) {
                other.setDirty(false);
                jEdit._closeBuffer(view, other, true);
            }
            while (first.insideCompoundEdit()) first.endCompoundEdit();
            NvimulatorUtilities.setCommandMode(view);
        }
    }

    static void send(View view, JEditTextArea ta, String tok) {
        long when = System.currentTimeMillis();
        if (tok.length() == 1) {
            char ch = tok.charAt(0);
            int mods = (Character.isUpperCase(ch) || "~!@#$%^&*()_+{}|:\"<>?".indexOf(ch) >= 0)
                    ? KeyEvent.SHIFT_DOWN_MASK : 0;
            dispatch(view, new KeyEvent(ta, KeyEvent.KEY_PRESSED, when, mods,
                    KeyEvent.getExtendedKeyCodeForChar(ch), ch));
            dispatch(view, new KeyEvent(ta, KeyEvent.KEY_TYPED, when, mods, KeyEvent.VK_UNDEFINED, ch));
            dispatch(view, new KeyEvent(ta, KeyEvent.KEY_RELEASED, when, mods,
                    KeyEvent.getExtendedKeyCodeForChar(ch), ch));
            return;
        }
        String name = tok.substring(1, tok.length() - 1);
        if (name.equals("menu-undo")) { // menus and toolbars go through invokeAction, not key events
            view.getInputHandler().invokeAction("undo");
            return;
        }
        if (name.equals("folds")) return; // only turns on indent folding, see runCase
        if (name.startsWith("fold")) {
            ta.getDisplayManager().collapseFold(Integer.parseInt(name.substring(4)));
            return;
        }
        if (name.startsWith("expand")) {
            ta.getDisplayManager().expandFolds(Integer.parseInt(name.substring(6)));
            return;
        }
        if (name.startsWith("narrow")) {
            String[] lines = name.substring(6).split("-");
            ta.getDisplayManager().narrow(Integer.parseInt(lines[0]), Integer.parseInt(lines[1]));
            return;
        }
        if (name.equals("select")) {
            ta.setSelection(new org.gjt.sp.jedit.textarea.Selection.Range(1, 3));
            return;
        }
        int mods = 0, code;
        if (name.startsWith("C-")) {
            mods = KeyEvent.CTRL_DOWN_MASK;
            code = KeyEvent.getExtendedKeyCodeForChar(name.charAt(2));
        } else {
            switch (name) {
                case "Esc": code = KeyEvent.VK_ESCAPE; break;
                case "CR": code = KeyEvent.VK_ENTER; break;
                case "BS": code = KeyEvent.VK_BACK_SPACE; break;
                case "Space": code = KeyEvent.VK_SPACE; break;
                case "Tab": code = KeyEvent.VK_TAB; break;
                default: throw new IllegalArgumentException(tok);
            }
        }
        dispatch(view, new KeyEvent(ta, KeyEvent.KEY_PRESSED, when, mods, code, KeyEvent.CHAR_UNDEFINED));
        dispatch(view, new KeyEvent(ta, KeyEvent.KEY_RELEASED, when, mods, code, KeyEvent.CHAR_UNDEFINED));
    }

    static void dispatch(View view, KeyEvent e) {
        view.getInputHandler().processKeyEvent(e, View.TEXT_AREA, false);
    }

    static List<String> tokenize(String keys) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < keys.length(); i++) {
            char c = keys.charAt(i);
            int close = c == '<' ? keys.indexOf('>', i) : -1;
            if (close > i + 1) {
                String name = keys.substring(i, close + 1);
                out.add(name.equals("<lt>") ? "<" : name);
                i = close;
            } else {
                out.add(String.valueOf(c));
            }
        }
        return out;
    }

    static String show(String s) {
        return s.replace("\n", "\\n");
    }
}
