package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The pull-down search's pure parts: match ranking, the calculator and the settings catalog. */
public class SearchLogicTest {
    @Test
    public void matchRanksExactThenPrefixThenWordThenSubstringThenFuzzy() {
        int exact = Match.score("chrome", "Chrome");
        int prefix = Match.score("chro", "Chrome");
        int word = Match.score("chro", "Google Chrome");
        int substring = Match.score("hrom", "Chrome");
        int fuzzy = Match.score("gml", "Gmail");
        assertTrue(exact > prefix && prefix > word && word > substring && substring > fuzzy && fuzzy > 0);
        assertEquals(0, Match.score("xyz", "Chrome"));
        assertEquals(0, Match.score("mg", "Gmail")); // letters out of order
    }

    @Test
    public void matchIgnoresCaseAndAccents() {
        assertEquals(Match.score("cafe", "cafe"), Match.score("CAFÉ", "Café"));
        assertEquals(Match.score("resume", "resume notes"), Match.score("résumé", "Resume Notes"));
    }

    @Test
    public void normFoldsCaseAndAccentsAndTrims() {
        assertEquals("", Match.norm(null));
        assertEquals("", Match.norm("  "));
        assertEquals("google chrome 2", Match.norm(" Google CHROME 2\t"));
        assertEquals("cafe", Match.norm("CAF\u00c9")); // one precomposed letter
        assertEquals("cafe", Match.norm("Cafe\u0301")); // a plain letter and a combining accent
        assertEquals("my resume \u6771\u4eac", Match.norm("My R\u00e9sum\u00e9 \u6771\u4eac"));
        assertEquals("i", Match.norm("\u0130")); // Turkish dotted capital
    }

    @Test
    public void matchUsesKeywordsBelowTheTitle() {
        assertTrue(Match.score("wifi", "Wi-Fi", "wifi") > Match.score("wifi", "Wi-Fi"));
        assertTrue(Match.score("chrome", "Chrome") > Match.score("chrome", "New tab", "Chrome"));
        assertEquals(1, Match.score("", "Anything")); // an empty query lists everything
    }

    @Test
    public void matchForgivesOneSlipInALongEnoughQuery() {
        assertTrue(Match.score("stetings", "Settings") > 0); // two letters swapped
        assertTrue(Match.score("chorme", "Chrome") > 0);
        assertTrue(Match.score("gmial", "Gmail") > 0);
        assertTrue(Match.score("calandar", "Google Calendar") > 0); // a wrong letter, in a later word
        assertTrue(Match.score("camra", "Camera") > 0); // a letter missing
        assertTrue(Match.score("chrome", "Chrome") > Match.score("chorme", "Chrome")); // a slip ranks lower
        assertEquals(0, Match.score("wxyz", "Settings"));
        assertEquals(0, Match.score("ab", "ba")); // too short to guess
    }

    @Test
    public void calcPercentages() {
        assertEquals(96.0, Calc.eval("80 + 20%"), 1e-9); // 20% of the 80, added
        assertEquals(64.0, Calc.eval("80 - 20%"), 1e-9);
        assertEquals(16.0, Calc.eval("80 * 20%"), 1e-9);
        assertEquals(105.0, Calc.eval("100 + 5%"), 1e-9);
        assertEquals(24.0, Calc.eval("(10 + 10) + 20%"), 1e-9);
        assertEquals(1.0, Calc.eval("10 % 3"), 0); // still a remainder
        assertEquals(2.0, Calc.eval("10 %3 + 1"), 0);
        assertEquals(110.0, Calc.eval("10 + 50*2 + 0%"), 1e-9);
        assertNull(Calc.eval("20%")); // a bare percentage is not a sum to show
        assertEquals(105.0, Calc.eval("100 + (5)"), 1e-9);
        assertEquals(100.05, Calc.eval("100 + (5%)"), 1e-9); // in brackets it is a plain 0.05
    }

    @Test
    public void calcPercentageInAPowerIsAPlainNumber() {
        assertEquals(100 + Math.sqrt(2), Calc.eval("100+2^50%"), 1e-9); // not (2^0.5)% of the 100
        assertEquals(10.0025, Calc.eval("10+5%^2"), 1e-9);
        assertEquals(100 - Math.sqrt(2), Calc.eval("100-2^50%"), 1e-9);
        assertEquals(96.0, Calc.eval("80+20%"), 1e-9);
        assertEquals(95.0, Calc.eval("100-5%"), 1e-9);
        assertEquals(95.0, Calc.eval("100+-5%"), 1e-9); // a signed percentage is still one
    }

    @Test
    public void picksLiftWhatYouOpenedForWhatYouTyped() {
        String saved = Picks.record("", "chr", "app:com.android.chrome");
        assertTrue(Picks.boost(saved, "chr", "app:com.android.chrome") >= Picks.BOOST);
        assertTrue(Picks.boost(saved, "ch", "app:com.android.chrome") >= Picks.BOOST); // the start of it
        assertEquals(0, Picks.boost(saved, "chrx", "app:com.android.chrome")); // typed something else
        assertEquals(0, Picks.boost(saved, "chr", "app:other"));
        assertEquals(0, Picks.boost(saved, "", "app:com.android.chrome"));
        String twice = Picks.record(saved, "chr", "app:com.android.chrome");
        assertTrue(Picks.boost(twice, "chr", "app:com.android.chrome") > Picks.boost(saved, "chr", "app:com.android.chrome"));
        assertEquals(1, twice.split("\n").length); // the same pick is one line
    }

    @Test
    public void picksIgnoreBadInputAndStayBounded() {
        assertEquals("", Picks.record("", "  ", "app:x"));
        assertEquals(0, Picks.boost("garbage\nmore\tgarbage", "g", "app:x"));
        String saved = "";
        for (int i = 0; i < Picks.MAX + 20; i++) saved = Picks.record(saved, "q" + i, "app:" + i);
        assertEquals(Picks.MAX, saved.split("\n").length);
        assertTrue(Picks.boost(saved, "q" + (Picks.MAX + 19), "app:" + (Picks.MAX + 19)) > 0); // newest kept
    }

    @Test
    public void calcEvaluatesArithmetic() {
        assertEquals(87.0, Calc.eval("12*7+3"), 0);
        assertEquals(20.0, Calc.eval("(2+3)*4"), 0);
        assertEquals(-4.0, Calc.eval("-2^2"), 0);
        assertEquals(512.0, Calc.eval("2^3^2"), 0); // right-associative
        assertEquals(1.0, Calc.eval("10 % 3"), 0);
        assertEquals(0.75, Calc.eval("1.5/2"), 0);
        assertEquals(-5.0, Calc.eval("-5"), 0);
    }

    @Test
    public void calcRejectsAnythingElse() {
        assertNull(Calc.eval("chrome"));
        assertNull(Calc.eval("2+"));
        assertNull(Calc.eval("12")); // a bare number is not a sum to show
        assertNull(Calc.eval("(1+2"));
        assertNull(Calc.eval("1/0"));
        assertNull(Calc.eval("1.2.3+1"));
        assertNull(Calc.eval(""));
    }

    @Test
    public void calcFormatsWithoutTrailingZero() {
        assertEquals("87", Calc.format(87.0));
        assertEquals("0.75", Calc.format(0.75));
        assertEquals("0.333333333333", Calc.format(1.0 / 3));
        assertEquals("-4", Calc.format(-4.0));
    }

    @Test
    public void settingsCatalogFindsScreensByWhatPeopleType() {
        assertEquals("Wi-Fi", best("wifi"));
        assertEquals("Dark theme", best("dark"));
        assertEquals("Bluetooth", best("bt"));
        assertEquals("Battery", best("battery"));
        assertEquals("Developer options", best("adb"));
    }

    private static String best(String q) {
        SettingsCatalog.Entry top = null;
        for (SettingsCatalog.Entry e : SettingsCatalog.ALL) {
            if (e.score(q) > 0 && (top == null || e.score(q) > top.score(q))) top = e;
        }
        return top == null ? null : top.title;
    }

    @Test
    public void letterStripFilesNamesUnderTheirFirstLetter() {
        assertEquals(0, LetterStrip.slot("Alarm"));
        assertEquals(0, LetterStrip.slot("  apple"));
        assertEquals(4, LetterStrip.slot("\u00c9toile")); // accents fold to the plain letter
        assertEquals(LetterStrip.SLOTS - 1, LetterStrip.slot("1Password"));
        assertEquals(LetterStrip.SLOTS - 1, LetterStrip.slot(""));
        assertEquals(LetterStrip.SLOTS - 1, LetterStrip.slot(null));
    }
}
