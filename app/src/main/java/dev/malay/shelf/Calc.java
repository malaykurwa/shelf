package dev.malay.shelf;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * Arithmetic typed into search: + - * / % ^, parentheses, decimals and unary minus. Pure Java.
 * Grammar: sum = product (('+'|'-') product)*, product = unary (('*'|'/'|'%') unary)*,
 * unary = '-' unary | power, power = atom ('^' unary)?, atom = number | '(' sum ')'.
 */
final class Calc {
    private final String s;
    private int i;
    private boolean sawOperator;

    private Calc(String s) { this.s = s; }

    /** The value, or null when the text is not pure arithmetic with at least one operator. */
    static Double eval(String text) {
        if (text == null) return null;
        Calc c = new Calc(text.replace(" ", ""));
        try {
            double v = c.sum();
            if (c.i != c.s.length() || !c.sawOperator || Double.isNaN(v) || Double.isInfinite(v)) return null;
            return v;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 87.0 reads "87"; long fractions are cut to 12 significant digits. */
    static String format(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return Long.toString((long) v);
        return new BigDecimal(v).round(new MathContext(12)).stripTrailingZeros().toPlainString();
    }

    private boolean eat(char c) {
        if (i < s.length() && s.charAt(i) == c) {
            i++;
            if (c != '(' && c != ')') sawOperator = true;
            return true;
        }
        return false;
    }

    private double sum() {
        double v = product();
        while (true) {
            if (eat('+')) v += product();
            else if (eat('-')) v -= product();
            else return v;
        }
    }

    private double product() {
        double v = unary();
        while (true) {
            if (eat('*')) v *= unary();
            else if (eat('/')) v /= unary();
            else if (eat('%')) v %= unary();
            else return v;
        }
    }

    private double unary() {
        return eat('-') ? -unary() : power();
    }

    private double power() {
        double base = atom();
        return eat('^') ? Math.pow(base, unary()) : base;
    }

    private double atom() {
        if (eat('(')) {
            double v = sum();
            if (!eat(')')) throw new IllegalArgumentException("missing )");
            return v;
        }
        int start = i;
        while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
        if (start == i) throw new IllegalArgumentException("number expected at " + i);
        return Double.parseDouble(s.substring(start, i)); // "1.2.3" throws NumberFormatException
    }
}
