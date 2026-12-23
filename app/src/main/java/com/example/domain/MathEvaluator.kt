package com.example.domain

import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Safe recursive-descent mathematical expression evaluator for CLI `calc`.
 * Supports + - * / % ^ ( ), hex (0xFF), binary (0b1010), pi, e, sqrt, sin, cos, tan, ln, log.
 */
object MathEvaluator {

    fun evaluate(expression: String): Result<Double> = runCatching {
        val parser = Parser(expression.trim())
        val value = parser.parseExpression()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected token at position ${parser.pos}: '${parser.peek()}'")
        }
        value
    }

    fun formatResult(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return value.toString()
        val longVal = value.toLong()
        return if (value == longVal.toDouble() && longVal in -999_999_999_999L..999_999_999_999L) {
            val hex = "0x${java.lang.Long.toHexString(longVal).uppercase()}"
            "$longVal  ($hex)"
        } else {
            String.format("%.6f", value).trimEnd('0').trimEnd('.')
        }
    }

    private class Parser(private val input: String) {
        var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length
        fun peek(): Char = if (pos < input.length) input[pos] else '\u0000'
        fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun eat(ch: Char): Boolean {
            skipWhitespace()
            if (peek() == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+') -> x + parseTerm()
                    eat('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                x = when {
                    eat('*') -> x * parsePower()
                    eat('/') -> {
                        val denom = parsePower()
                        if (denom == 0.0) throw ArithmeticException("Division by zero")
                        x / denom
                    }
                    eat('%') -> x % parsePower()
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (eat('^')) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            if (eat('+')) return parseUnary()
            if (eat('-')) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (eat('(')) {
                val x = parseExpression()
                if (!eat(')')) throw IllegalArgumentException("Missing closing ')'")
                return x
            }

            // Hex (0x...) or binary (0b...)
            if (pos + 1 < input.length && input[pos] == '0' && (input[pos + 1] == 'x' || input[pos + 1] == 'X')) {
                pos += 2
                val start = pos
                while (pos < input.length && (input[pos].isDigit() || input[pos].lowercaseChar() in 'a'..'f')) pos++
                if (pos == start) throw IllegalArgumentException("Invalid hex literal")
                return input.substring(start, pos).toLong(16).toDouble()
            }
            if (pos + 1 < input.length && input[pos] == '0' && (input[pos + 1] == 'b' || input[pos + 1] == 'B')) {
                pos += 2
                val start = pos
                while (pos < input.length && (input[pos] == '0' || input[pos] == '1')) pos++
                if (pos == start) throw IllegalArgumentException("Invalid binary literal")
                return input.substring(start, pos).toLong(2).toDouble()
            }

            // Decimal number
            val start = pos
            if (peek().isDigit() || peek() == '.') {
                while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
                return input.substring(start, pos).toDouble()
            }

            // Functions & constants
            if (peek().isLetter()) {
                while (pos < input.length && (input[pos].isLetterOrDigit() || input[pos] == '_')) pos++
                val name = input.substring(start, pos).lowercase()
                return when (name) {
                    "pi" -> Math.PI
                    "e" -> Math.E
                    "sqrt" -> sqrt(parseArg())
                    "sin" -> sin(parseArg())
                    "cos" -> cos(parseArg())
                    "tan" -> tan(parseArg())
                    "ln" -> ln(parseArg())
                    "log" -> log10(parseArg())
                    else -> throw IllegalArgumentException("Unknown identifier: $name")
                }
            }

            throw IllegalArgumentException("Unexpected character '${peek()}' at position $pos")
        }

        private fun parseArg(): Double {
            if (!eat('(')) throw IllegalArgumentException("Expected '(' for function argument")
            val arg = parseExpression()
            if (!eat(')')) throw IllegalArgumentException("Expected ')' after function argument")
            return arg
        }
    }
}
