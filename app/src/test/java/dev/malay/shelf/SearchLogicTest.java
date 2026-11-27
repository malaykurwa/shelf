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
    public void matchUsesKeywordsBelowTheTitle() {
        assertTrue(Match.score("wifi", "Wi-Fi", "wifi") > Match.score("wifi", "Wi-Fi"));
        assertTrue(Match.score("chrome", "Chrome") > Match.score("chrome", "New tab", "Chrome"));
        assertEquals(1, Match.score("", "Anything")); // an empty query lists everything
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
}
