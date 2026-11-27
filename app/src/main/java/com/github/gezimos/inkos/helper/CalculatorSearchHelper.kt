package com.github.gezimos.inkos.helper

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import com.github.gezimos.inkos.R
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class CalculatorResult(
    val expression: String,
    val formattedResult: String,
    val fullText: String
)

object CalculatorSearchHelper {

    private val IMPLICIT_X_REGEX = Regex("(?<=[0-9)])\\s*[xX]\\s*(?=[0-9(])")
    private val HAS_OPERATOR_OR_FUNC = Regex("[+\\-*/×÷^%(]|\\b(sqrt|abs|sin|cos|tan|log|ln)\\s*\\(", RegexOption.IGNORE_CASE)
    private val HAS_DIGIT_OR_CONST = Regex("[0-9]|\\b(pi|e)\\b", RegexOption.IGNORE_CASE)

    fun evaluate(rawQuery: String): CalculatorResult? {
        val trimmed = rawQuery.trim().removeSuffix("=").trim()
        if (trimmed.length < 2) return null
        if (!HAS_DIGIT_OR_CONST.containsMatchIn(trimmed)) return null
        if (!HAS_OPERATOR_OR_FUNC.containsMatchIn(trimmed)) return null

        // Normalize visual operators and comma decimal separator
        val normalized = trimmed
            .replace('×', '*')
            .replace('÷', '/')
            .replace(',', '.')
            .replace(IMPLICIT_X_REGEX, "*")

        val parser = ExpressionParser(normalized)
        val value = try {
            parser.parse()
        } catch (_: Exception) {
            null
        } ?: return null

        if (value.isNaN() || value.isInfinite()) return null

        val formatted = formatNumber(value) ?: return null
        val displayExpr = trimmed
            .replace(Regex("\\s+"), " ")
        return CalculatorResult(
            expression = displayExpr,
            formattedResult = formatted,
            fullText = "$displayExpr = $formatted"
        )
    }

    fun copyToClipboard(context: Context, text: String) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Calculator", text))
            Toast.makeText(
                context,
                context.getString(R.string.calc_copied_fmt, text),
                Toast.LENGTH_SHORT
            ).show()
        } catch (_: Exception) {}
    }

    private fun formatNumber(value: Double): String? {
        if (value.isNaN() || value.isInfinite()) return null
        if (value == 0.0 || abs(value) < 1e-12) return "0"
        val absVal = abs(value)
        if (absVal >= 1e12 || absVal < 1e-8) {
            return String.format(java.util.Locale.US, "%.6g", value)
        }
        return try {
            val bd = BigDecimal.valueOf(value)
                .setScale(10, RoundingMode.HALF_UP)
                .stripTrailingZeros()
            if (bd.compareTo(BigDecimal.ZERO) == 0) "0" else bd.toPlainString()
        } catch (_: Exception) {
            value.toString()
        }
    }

    private class ExpressionParser(private val input: String) {
        private var pos = 0

        fun parse(): Double {
            val result = parseExpression()
            skipSpaces()
            if (pos != input.length) {
                throw IllegalArgumentException("Unexpected trailing character at $pos")
            }
            return result
        }

        private fun skipSpaces() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? {
            skipSpaces()
            return if (pos < input.length) input[pos] else null
        }

        private fun match(ch: Char): Boolean {
            if (peek() == ch) {
                pos++
                return true
            }
            return false
        }

        // expression := term ( ('+' | '-') term )*
        private fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                val op = peek()
                if (op == '+' || op == '-') {
                    pos++
                    val rightParsed = parseTermWithPercentInfo()
                    val right = if (rightParsed.isPercent) {
                        left * rightParsed.value
                    } else {
                        rightParsed.value
                    }
                    left = if (op == '+') left + right else left - right
                } else {
                    break
                }
            }
            return left
        }

        private data class TermValue(val value: Double, val isPercent: Boolean)

        // term := factor ( ('*' | '/') factor | implicit '(' factor )*
        private fun parseTerm(): Double = parseTermWithPercentInfo().value

        private fun parseTermWithPercentInfo(): TermValue {
            var leftInfo = parsePowerWithPercentInfo()
            var value = leftInfo.value
            var isSimplePercent = leftInfo.isPercent

            while (true) {
                val ch = peek()
                when {
                    ch == '*' -> {
                        pos++
                        value *= parsePower()
                        isSimplePercent = false
                    }
                    ch == '/' -> {
                        pos++
                        val divisor = parsePower()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        value /= divisor
                        isSimplePercent = false
                    }
                    ch == '(' -> {
                        // Implicit multiplication: e.g. 2(3+4) or (2+3)(4+5)
                        value *= parsePower()
                        isSimplePercent = false
                    }
                    else -> break
                }
            }
            return TermValue(value, isSimplePercent)
        }

        // power := unary ( '^' power )?
        private fun parsePower(): Double = parsePowerWithPercentInfo().value

        private fun parsePowerWithPercentInfo(): TermValue {
            val baseInfo = parseUnaryWithPercentInfo()
            return if (match('^')) {
                val exp = parsePower()
                TermValue(baseInfo.value.pow(exp), false)
            } else {
                baseInfo
            }
        }

        // unary := ('+' | '-') unary | postfix
        private fun parseUnaryWithPercentInfo(): TermValue {
            val ch = peek()
            return when (ch) {
                '+' -> {
                    pos++
                    parseUnaryWithPercentInfo()
                }
                '-' -> {
                    pos++
                    val inner = parseUnaryWithPercentInfo()
                    TermValue(-inner.value, inner.isPercent)
                }
                else -> parsePostfix()
            }
        }

        // postfix := primary '%'*
        private fun parsePostfix(): TermValue {
            var value = parsePrimary()
            var percent = false
            while (match('%')) {
                value /= 100.0
                percent = true
            }
            return TermValue(value, percent)
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of expression")

            if (match('(')) {
                val inner = parseExpression()
                if (!match(')')) throw IllegalArgumentException("Missing closing parenthesis")
                return inner
            }

            val ch = input[pos]
            if (ch.isDigit() || ch == '.') {
                return parseNumber()
            }

            if (ch.isLetter()) {
                val start = pos
                while (pos < input.length && input[pos].isLetter()) pos++
                val ident = input.substring(start, pos).lowercase()
                return when (ident) {
                    "pi" -> Math.PI
                    "e" -> Math.E
                    "sqrt", "abs", "sin", "cos", "tan", "log", "ln" -> {
                        if (!match('(')) throw IllegalArgumentException("Expected '(' after $ident")
                        val arg = parseExpression()
                        if (!match(')')) throw IllegalArgumentException("Missing ')' after $ident")
                        when (ident) {
                            "sqrt" -> {
                                if (arg < 0.0) throw ArithmeticException("Negative sqrt")
                                sqrt(arg)
                            }
                            "abs" -> abs(arg)
                            "sin" -> sin(Math.toRadians(arg))
                            "cos" -> cos(Math.toRadians(arg))
                            "tan" -> tan(Math.toRadians(arg))
                            "log" -> {
                                if (arg <= 0.0) throw ArithmeticException("Non-positive log")
                                log10(arg)
                            }
                            "ln" -> {
                                if (arg <= 0.0) throw ArithmeticException("Non-positive ln")
                                ln(arg)
                            }
                            else -> throw IllegalArgumentException("Unknown function $ident")
                        }
                    }
                    else -> throw IllegalArgumentException("Unknown identifier $ident")
                }
            }

            throw IllegalArgumentException("Unexpected char '$ch' at $pos")
        }

        private fun parseNumber(): Double {
            val start = pos
            var hasDot = false
            var hasDigit = false
            while (pos < input.length) {
                val c = input[pos]
                if (c.isDigit()) {
                    hasDigit = true
                    pos++
                } else if (c == '.' && !hasDot) {
                    hasDot = true
                    pos++
                } else {
                    break
                }
            }
            if (!hasDigit) throw IllegalArgumentException("Invalid number at $start")
            return input.substring(start, pos).toDouble()
        }
    }
}
