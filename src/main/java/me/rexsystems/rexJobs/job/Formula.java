package me.rexsystems.rexJobs.job;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;

/**
 * A small math expression, parsed once and evaluated many times. Used for the XP curve and income scaling, so
 * server owners can write {@code 100 * level ^ 1.4 + 50} in the config instead of picking from fixed presets.
 *
 * <p>Supports numbers, the variables it was compiled with, {@code + - * / % ^}, parentheses, unary minus and the
 * functions {@code min max pow sqrt abs floor ceil round log ln exp}.</p>
 */
public final class Formula {

    @FunctionalInterface
    private interface Node {
        double eval(double[] vars);
    }

    private final String source;
    private final List<String> variables;
    private final Node root;

    private Formula(String source, List<String> variables, Node root) {
        this.source = source;
        this.variables = variables;
        this.root = root;
    }

    /**
     * @throws IllegalArgumentException with a readable reason when the expression is wrong
     */
    public static Formula compile(String expression, String... variables) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("empty formula");
        }
        List<String> names = new ArrayList<>();
        for (String variable : variables) {
            names.add(variable.toLowerCase(Locale.ROOT));
        }
        Parser parser = new Parser(expression, names);
        Node node = parser.parseExpression();
        parser.skipSpaces();
        if (parser.pos < expression.length()) {
            throw new IllegalArgumentException("unexpected '" + expression.charAt(parser.pos) + "' at position "
                    + (parser.pos + 1));
        }
        return new Formula(expression, List.copyOf(names), node);
    }

    /**
     * Values are given in the order the variables were named in {@link #compile}.
     */
    public double eval(double... values) {
        if (values.length != variables.size()) {
            throw new IllegalArgumentException("expected " + variables.size() + " values, got " + values.length);
        }
        double result = root.eval(values);
        return Double.isFinite(result) ? result : 0.0D;
    }

    public String source() {
        return source;
    }

    @Override
    public String toString() {
        return source;
    }

    private static final class Parser {
        private final String text;
        private final List<String> variables;
        private int pos;

        Parser(String text, List<String> variables) {
            this.text = text;
            this.variables = variables;
        }

        void skipSpaces() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        boolean eat(char expected) {
            skipSpaces();
            if (pos < text.length() && text.charAt(pos) == expected) {
                pos++;
                return true;
            }
            return false;
        }

        Node parseExpression() {
            Node left = parseTerm();
            while (true) {
                if (eat('+')) {
                    left = binary(left, parseTerm(), Double::sum);
                } else if (eat('-')) {
                    left = binary(left, parseTerm(), (a, b) -> a - b);
                } else {
                    return left;
                }
            }
        }

        Node parseTerm() {
            Node left = parseUnary();
            while (true) {
                if (eat('*')) {
                    left = binary(left, parseUnary(), (a, b) -> a * b);
                } else if (eat('/')) {
                    left = binary(left, parseUnary(), (a, b) -> b == 0 ? 0 : a / b);
                } else if (eat('%')) {
                    left = binary(left, parseUnary(), (a, b) -> b == 0 ? 0 : a % b);
                } else {
                    return left;
                }
            }
        }

        Node parseUnary() {
            if (eat('-')) {
                Node inner = parseUnary();
                return vars -> -inner.eval(vars);
            }
            if (eat('+')) {
                return parseUnary();
            }
            return parsePower();
        }

        // Power binds tighter than unary minus on its left and is right associative: 2^3^2 = 2^9.
        Node parsePower() {
            Node base = parseAtom();
            if (eat('^')) {
                Node exponent = parseUnary();
                return binary(base, exponent, Math::pow);
            }
            return base;
        }

        Node parseAtom() {
            skipSpaces();
            if (pos >= text.length()) {
                throw new IllegalArgumentException("formula ends too early");
            }
            char c = text.charAt(pos);
            if (c == '(') {
                pos++;
                Node inner = parseExpression();
                if (!eat(')')) {
                    throw new IllegalArgumentException("missing ')'");
                }
                return inner;
            }
            if (Character.isDigit(c) || c == '.') {
                int start = pos;
                while (pos < text.length() && (Character.isDigit(text.charAt(pos)) || text.charAt(pos) == '.')) {
                    pos++;
                }
                double value;
                try {
                    value = Double.parseDouble(text.substring(start, pos));
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("bad number '" + text.substring(start, pos) + "'");
                }
                return vars -> value;
            }
            if (Character.isLetter(c) || c == '_') {
                int start = pos;
                while (pos < text.length() && (Character.isLetterOrDigit(text.charAt(pos)) || text.charAt(pos) == '_')) {
                    pos++;
                }
                String name = text.substring(start, pos).toLowerCase(Locale.ROOT);
                skipSpaces();
                if (pos < text.length() && text.charAt(pos) == '(') {
                    pos++;
                    return function(name);
                }
                int index = variables.indexOf(name);
                if (index < 0) {
                    throw new IllegalArgumentException("unknown variable '" + name + "' (allowed: "
                            + String.join(", ", variables) + ")");
                }
                return vars -> vars[index];
            }
            throw new IllegalArgumentException("unexpected '" + c + "' at position " + (pos + 1));
        }

        private Node function(String name) {
            List<Node> args = new ArrayList<>();
            if (!eat(')')) {
                do {
                    args.add(parseExpression());
                } while (eat(','));
                if (!eat(')')) {
                    throw new IllegalArgumentException("missing ')' after " + name + "(...");
                }
            }
            return switch (name) {
                case "min" -> two(name, args, Math::min);
                case "max" -> two(name, args, Math::max);
                case "pow" -> two(name, args, Math::pow);
                case "sqrt" -> one(name, args, Math::sqrt);
                case "abs" -> one(name, args, Math::abs);
                case "floor" -> one(name, args, Math::floor);
                case "ceil" -> one(name, args, Math::ceil);
                case "round" -> one(name, args, v -> (double) Math.round(v));
                case "log" -> one(name, args, Math::log10);
                case "ln" -> one(name, args, Math::log);
                case "exp" -> one(name, args, Math::exp);
                default -> throw new IllegalArgumentException("unknown function '" + name + "'");
            };
        }

        private static Node one(String name, List<Node> args, DoubleUnaryOperator op) {
            if (args.size() != 1) {
                throw new IllegalArgumentException(name + "() takes 1 value");
            }
            Node a = args.get(0);
            return vars -> op.applyAsDouble(a.eval(vars));
        }

        private static Node two(String name, List<Node> args, DoubleBinaryOperator op) {
            if (args.size() != 2) {
                throw new IllegalArgumentException(name + "() takes 2 values");
            }
            Node a = args.get(0);
            Node b = args.get(1);
            return vars -> op.applyAsDouble(a.eval(vars), b.eval(vars));
        }

        private static Node binary(Node left, Node right, DoubleBinaryOperator op) {
            return vars -> op.applyAsDouble(left.eval(vars), right.eval(vars));
        }
    }
}
