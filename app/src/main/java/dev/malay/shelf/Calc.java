package dev.malay.shelf;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * Arithmetic typed into search: + - * / % ^, parentheses, decimals and unary minus. Pure Java.
 * Grammar: sum = product (('+'|'-') product)*, product = unary (('*'|'/'|'%') unary)*,
 * unary = '-' unary | power, power = atom ('^' unary)?, atom = number '%'? | '(' sum ')'.
 * A '%' straight after a number, and not before another operand, is a percentage: "20%" is 0.2, and in
 * "80 + 20%" it is 20% of the 80, so that reads 96. Anywhere else '%' is the remainder.
 */
final class Calc {
    private final String s;
    private int i;
    private boolean sawOperator;
    /** The product just read was a lone percentage ("20%"), which "+" and "-" apply to the left side. */
    private boolean percentTerm;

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
            if (eat('+')) {
                double t = product();
                v += percentTerm ? v * t : t;
            } else if (eat('-')) {
                double t = product();
                v -= percentTerm ? v * t : t;
            } else {
                return v;
            }
        }
    }

    private double product() {
        percentTerm = false;
        double v = unary();
        boolean lone = percentTerm, chained = false;
        while (true) {
            if (eat('*')) { v *= unary(); chained = true; }
            else if (eat('/')) { v /= unary(); chained = true; }
            else if (eat('%')) { v %= unary(); chained = true; }
            else {
                percentTerm = lone && !chained;
                return v;
            }
        }
    }

    private double unary() {
        return eat('-') ? -unary() : power();
    }

    private double power() {
        double base = atom();
        if (!eat('^')) return base;
        double v = Math.pow(base, unary());
        percentTerm = false; // "5%^2" and "2^50%" are plain numbers: only a bare "5%" applies to the left side
        return v;
    }

    private double atom() {
        if (eat('(')) {
            double v = sum();
            if (!eat(')')) throw new IllegalArgumentException("missing )");
            percentTerm = false; // "(5%)" is a number now; only a bare "5%" applies to the left side
            return v;
        }
        int start = i;
        while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
        if (start == i) throw new IllegalArgumentException("number expected at " + i);
        double n = Double.parseDouble(s.substring(start, i)); // "1.2.3" throws NumberFormatException
        if (i < s.length() && s.charAt(i) == '%' && endsOperand(i + 1)) {
            i++;
            percentTerm = true;
            return n / 100;
        }
        return n;
    }

    /** After a '%': nothing, a closing bracket or an operator, so the % cannot be a remainder. */
    private boolean endsOperand(int at) {
        return at >= s.length() || ")+-*/^".indexOf(s.charAt(at)) >= 0;
    }
}
