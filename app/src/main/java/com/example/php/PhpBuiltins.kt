package com.example.php

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

object PhpBuiltins {

    const val JSON_NUMERIC_CHECK = 32
    const val JSON_UNESCAPED_SLASHES = 64
    const val JSON_PRETTY_PRINT = 128
    const val JSON_UNESCAPED_UNICODE = 256
    const val PREG_SPLIT_NO_EMPTY = 1

    val supportedFunctionNames: Set<String> = setOf(
        // Date & Time
        "time", "microtime", "date", "date_default_timezone_set", "date_default_timezone_get",
        "mktime", "strtotime",
        // Strings & Regex
        "strlen", "mb_strlen", "substr", "mb_substr", "strpos",
        "str_contains", "str_starts_with", "str_ends_with",
        "str_replace", "str_ireplace", "strtolower", "mb_strtolower", "strtoupper", "mb_strtoupper",
        "ucfirst", "trim", "ltrim", "rtrim", "explode", "implode", "join",
        "str_repeat", "str_pad", "sprintf", "number_format",
        "htmlspecialchars", "htmlentities", "nl2br", "strip_tags",
        "preg_match", "preg_replace", "preg_split",
        // Math
        "abs", "round", "ceil", "floor", "min", "max", "pow", "sqrt",
        "sin", "cos", "tan", "deg2rad", "rad2deg", "pi", "fmod", "intdiv",
        "rand", "mt_rand",
        // Arrays & Types
        "count", "sizeof", "is_array", "is_string", "is_int", "is_integer",
        "is_float", "is_double", "is_bool", "is_null", "is_numeric",
        "in_array", "array_key_exists", "array_keys", "array_values", "array_reverse",
        "array_merge", "array_slice", "array_sum", "array_map", "array_filter", "array_reduce",
        "array_search", "array_unique", "array_flip", "array_diff", "array_intersect",
        "sort", "rsort", "asort", "arsort", "ksort", "krsort",
        "array_push", "array_pop", "array_shift", "array_unshift",
        "range",
        // Language pseudo-functions recognized by parser
        "isset", "empty", "unset", "array", "echo", "print",
        // JSON, encoding, conversions, constants & debug
        "intval", "floatval", "doubleval", "strval", "boolval",
        "json_encode", "json_decode", "base64_encode", "base64_decode",
        "urlencode", "urldecode", "md5", "sha1", "define",
        "error_log", "print_r", "var_dump"
    )

    fun isTimeOrRandomFunction(name: String): Boolean = name.lowercase(Locale.US) in setOf(
        "time", "microtime", "date", "strtotime", "mktime", "rand", "mt_rand"
    )

    interface Host {
        var timeZoneId: String
        fun invokeCallable(callable: PhpVal, args: List<PhpVal>, line: Int): PhpVal
        fun setConstant(name: String, value: PhpVal)
        fun log(message: String)
        fun appendOutput(text: String)
    }

    fun invoke(name: String, args: List<PhpVal>, host: Host, line: Int): PhpVal? {
        return when (name.lowercase(Locale.US)) {
            // Date & Time
            "time" -> PhpInt(System.currentTimeMillis() / 1000L)
            "microtime" -> {
                val nowMs = System.currentTimeMillis()
                val asFloat = args.firstOrNull()?.toPhpBool() == true
                if (asFloat) {
                    PhpFloat(nowMs / 1000.0)
                } else {
                    val sec = nowMs / 1000L
                    val frac = (nowMs % 1000L) / 1000.0
                    PhpString(String.format(Locale.US, "%.6f %d", frac, sec))
                }
            }
            "date" -> {
                val format = args.getOrNull(0)?.toPhpString() ?: return PhpString("")
                val tsSeconds = args.getOrNull(1)?.toPhpLong() ?: (System.currentTimeMillis() / 1000L)
                PhpString(formatPhpDate(format, tsSeconds * 1000L, host.timeZoneId))
            }
            "date_default_timezone_set" -> {
                val tz = args.getOrNull(0)?.toPhpString()?.trim().orEmpty()
                if (tz.isNotEmpty()) {
                    host.timeZoneId = tz
                    PhpBool(true)
                } else {
                    PhpBool(false)
                }
            }
            "date_default_timezone_get" -> PhpString(host.timeZoneId)
            "mktime" -> {
                val cal = Calendar.getInstance(TimeZone.getTimeZone(host.timeZoneId))
                if (args.size >= 1) cal.set(Calendar.HOUR_OF_DAY, args[0].toPhpLong().toInt())
                if (args.size >= 2) cal.set(Calendar.MINUTE, args[1].toPhpLong().toInt())
                if (args.size >= 3) cal.set(Calendar.SECOND, args[2].toPhpLong().toInt())
                if (args.size >= 4) cal.set(Calendar.MONTH, (args[3].toPhpLong().toInt() - 1).coerceIn(0, 11))
                if (args.size >= 5) cal.set(Calendar.DAY_OF_MONTH, args[4].toPhpLong().toInt())
                if (args.size >= 6) cal.set(Calendar.YEAR, args[5].toPhpLong().toInt())
                PhpInt(cal.timeInMillis / 1000L)
            }
            "strtotime" -> {
                val input = args.getOrNull(0)?.toPhpString()?.trim().orEmpty()
                val baseSec = args.getOrNull(1)?.toPhpLong() ?: (System.currentTimeMillis() / 1000L)
                parseStrToTime(input, baseSec, host.timeZoneId)?.let { PhpInt(it) } ?: PhpBool(false)
            }

            // Strings
            "strlen", "mb_strlen" -> PhpInt((args.getOrNull(0)?.toPhpString()?.length ?: 0).toLong())
            "substr", "mb_substr" -> {
                val str = args.getOrNull(0)?.toPhpString() ?: ""
                val start = args.getOrNull(1)?.toPhpLong()?.toInt() ?: 0
                val len = args.getOrNull(2)?.toPhpLong()?.toInt()
                PhpString(phpSubstr(str, start, len))
            }
            "strpos" -> {
                val hay = args.getOrNull(0)?.toPhpString() ?: ""
                val needle = args.getOrNull(1)?.toPhpString() ?: ""
                val offset = args.getOrNull(2)?.toPhpLong()?.toInt()?.coerceAtLeast(0) ?: 0
                val idx = if (offset <= hay.length) hay.indexOf(needle, offset) else -1
                if (idx >= 0) PhpInt(idx.toLong()) else PhpBool(false)
            }
            "str_contains" -> {
                val hay = args.getOrNull(0)?.toPhpString() ?: ""
                val needle = args.getOrNull(1)?.toPhpString() ?: ""
                PhpBool(hay.contains(needle))
            }
            "str_starts_with" -> {
                val hay = args.getOrNull(0)?.toPhpString() ?: ""
                val needle = args.getOrNull(1)?.toPhpString() ?: ""
                PhpBool(hay.startsWith(needle))
            }
            "str_ends_with" -> {
                val hay = args.getOrNull(0)?.toPhpString() ?: ""
                val needle = args.getOrNull(1)?.toPhpString() ?: ""
                PhpBool(hay.endsWith(needle))
            }
            "str_replace" -> phpStrReplace(args, ignoreCase = false)
            "str_ireplace" -> phpStrReplace(args, ignoreCase = true)
            "strtolower", "mb_strtolower" -> PhpString(args.getOrNull(0)?.toPhpString()?.lowercase(Locale.getDefault()) ?: "")
            "strtoupper", "mb_strtoupper" -> PhpString(args.getOrNull(0)?.toPhpString()?.uppercase(Locale.getDefault()) ?: "")
            "ucfirst" -> {
                val s = args.getOrNull(0)?.toPhpString() ?: ""
                PhpString(s.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() })
            }
            "trim" -> PhpString(args.getOrNull(0)?.toPhpString()?.trim() ?: "")
            "ltrim" -> PhpString(args.getOrNull(0)?.toPhpString()?.trimStart() ?: "")
            "rtrim" -> PhpString(args.getOrNull(0)?.toPhpString()?.trimEnd() ?: "")
            "explode" -> {
                val delim = args.getOrNull(0)?.toPhpString() ?: ""
                val str = args.getOrNull(1)?.toPhpString() ?: ""
                val limit = args.getOrNull(2)?.toPhpLong()?.toInt() ?: 0
                val parts = if (delim.isEmpty()) listOf(str) else if (limit > 0) str.split(delim, limit = limit) else str.split(delim)
                PhpArray.ofList(parts.map { PhpString(it) })
            }
            "implode", "join" -> {
                val first = args.getOrNull(0)
                val second = args.getOrNull(1)
                val (glue, arr) = if (first is PhpArray) {
                    "" to first
                } else {
                    (first?.toPhpString() ?: "") to (second as? PhpArray ?: PhpArray())
                }
                PhpString(arr.entries.values.joinToString(glue) { it.toPhpString() })
            }
            "str_repeat" -> {
                val s = args.getOrNull(0)?.toPhpString() ?: ""
                val times = args.getOrNull(1)?.toPhpLong()?.toInt()?.coerceIn(0, 5000) ?: 0
                PhpString(s.repeat(times))
            }
            "str_pad" -> {
                val s = args.getOrNull(0)?.toPhpString() ?: ""
                val len = args.getOrNull(1)?.toPhpLong()?.toInt()?.coerceIn(0, 4096) ?: 0
                val pad = args.getOrNull(2)?.toPhpString()?.ifEmpty { " " } ?: " "
                val padType = args.getOrNull(3)?.toPhpLong()?.toInt() ?: 1 // 0=left, 1=right
                if (s.length >= len) {
                    PhpString(s)
                } else {
                    val needed = len - s.length
                    val repeated = pad.repeat((needed / pad.length) + 1).take(needed)
                    PhpString(if (padType == 0) repeated + s else s + repeated)
                }
            }
            "sprintf" -> {
                val fmt = args.getOrNull(0)?.toPhpString() ?: ""
                PhpString(phpSprintf(fmt, args.drop(1)))
            }
            "number_format" -> {
                val num = args.getOrNull(0)?.toPhpDouble() ?: 0.0
                val decimals = args.getOrNull(1)?.toPhpLong()?.toInt()?.coerceIn(0, 12) ?: 0
                val decPoint = args.getOrNull(2)?.toPhpString()?.firstOrNull() ?: '.'
                val thousandsSep = args.getOrNull(3)?.toPhpString()?.firstOrNull()
                val symbols = DecimalFormatSymbols(Locale.US).apply {
                    decimalSeparator = decPoint
                    if (thousandsSep != null) groupingSeparator = thousandsSep
                }
                val pattern = buildString {
                    if (thousandsSep != null) append("#,##0") else append("0")
                    if (decimals > 0) {
                        append('.')
                        repeat(decimals) { append('0') }
                    }
                }
                val df = DecimalFormat(pattern, symbols)
                if (thousandsSep == null) df.isGroupingUsed = false
                PhpString(df.format(num))
            }
            "htmlspecialchars", "htmlentities" -> {
                val s = args.getOrNull(0)?.toPhpString() ?: ""
                PhpString(
                    s.replace("&", "&amp;")
                        .replace("<", "&lt;")
                        .replace(">", "&gt;")
                        .replace("\"", "&quot;")
                        .replace("'", "&#039;")
                )
            }
            "nl2br" -> {
                val s = args.getOrNull(0)?.toPhpString() ?: ""
                PhpString(s.replace("\r\n", "<br>\n").replace("\n", "<br>\n"))
            }
            "strip_tags" -> {
                val s = args.getOrNull(0)?.toPhpString() ?: ""
                PhpString(s.replace(Regex("<[^>]*>"), ""))
            }
            "preg_match" -> {
                val pattern = args.getOrNull(0)?.toPhpString() ?: ""
                val subject = args.getOrNull(1)?.toPhpString() ?: ""
                val regex = phpRegexToKotlin(pattern) ?: return PhpInt(0)
                PhpInt(if (regex.containsMatchIn(subject)) 1L else 0L)
            }
            "preg_replace" -> {
                val pattern = args.getOrNull(0)?.toPhpString() ?: ""
                val replacement = args.getOrNull(1)?.toPhpString() ?: ""
                val subject = args.getOrNull(2)?.toPhpString() ?: ""
                val regex = phpRegexToKotlin(pattern) ?: return PhpString(subject)
                PhpString(regex.replace(subject, replacement))
            }
            "preg_split" -> {
                val pattern = args.getOrNull(0)?.toPhpString() ?: ""
                val subject = args.getOrNull(1)?.toPhpString() ?: ""
                val limit = args.getOrNull(2)?.toPhpLong()?.toInt() ?: -1
                val flags = args.getOrNull(3)?.toPhpLong()?.toInt() ?: 0
                val regex = phpRegexToKotlin(pattern) ?: return PhpBool(false)
                val noEmpty = (flags and PREG_SPLIT_NO_EMPTY) != 0
                val rawParts = if (limit > 0) {
                    if (noEmpty) {
                        val all = regex.split(subject).filter { it.isNotEmpty() }
                        if (all.size <= limit) all else {
                            all.take(limit - 1) + all.drop(limit - 1).joinToString("")
                        }
                    } else {
                        regex.split(subject, limit = limit)
                    }
                } else {
                    val splitList = regex.split(subject)
                    if (noEmpty) splitList.filter { it.isNotEmpty() } else splitList
                }
                PhpArray.ofList(rawParts.map { PhpString(it) })
            }

            // Math
            "abs" -> {
                val v = args.getOrNull(0) ?: PhpInt(0)
                if (v is PhpFloat) PhpFloat(abs(v.value)) else PhpInt(abs(v.toPhpLong()))
            }
            "round" -> {
                val v = args.getOrNull(0)?.toPhpDouble() ?: 0.0
                val prec = args.getOrNull(1)?.toPhpLong()?.toInt()?.coerceIn(0, 12) ?: 0
                if (prec == 0) {
                    PhpFloat(round(v))
                } else {
                    val factor = 10.0.pow(prec)
                    PhpFloat(round(v * factor) / factor)
                }
            }
            "ceil" -> PhpFloat(ceil(args.getOrNull(0)?.toPhpDouble() ?: 0.0))
            "floor" -> PhpFloat(floor(args.getOrNull(0)?.toPhpDouble() ?: 0.0))
            "min" -> {
                val list = if (args.size == 1 && args[0] is PhpArray) (args[0] as PhpArray).entries.values.toList() else args
                list.minWithOrNull { a, b -> PhpOps.compare(a, b) } ?: PhpNull
            }
            "max" -> {
                val list = if (args.size == 1 && args[0] is PhpArray) (args[0] as PhpArray).entries.values.toList() else args
                list.maxWithOrNull { a, b -> PhpOps.compare(a, b) } ?: PhpNull
            }
            "pow" -> PhpOps.pow(args.getOrNull(0) ?: PhpInt(0), args.getOrNull(1) ?: PhpInt(1))
            "sqrt" -> PhpFloat(sqrt(args.getOrNull(0)?.toPhpDouble() ?: 0.0))
            "sin" -> PhpFloat(sin(args.getOrNull(0)?.toPhpDouble() ?: 0.0))
            "cos" -> PhpFloat(cos(args.getOrNull(0)?.toPhpDouble() ?: 0.0))
            "tan" -> PhpFloat(tan(args.getOrNull(0)?.toPhpDouble() ?: 0.0))
            "deg2rad" -> PhpFloat(Math.toRadians(args.getOrNull(0)?.toPhpDouble() ?: 0.0))
            "rad2deg" -> PhpFloat(Math.toDegrees(args.getOrNull(0)?.toPhpDouble() ?: 0.0))
            "pi" -> PhpFloat(Math.PI)
            "fmod" -> PhpFloat((args.getOrNull(0)?.toPhpDouble() ?: 0.0) % (args.getOrNull(1)?.toPhpDouble() ?: 1.0))
            "intdiv" -> {
                val a = args.getOrNull(0)?.toPhpLong() ?: 0L
                val b = args.getOrNull(1)?.toPhpLong() ?: 1L
                if (b == 0L) throw PhpRuntimeException("Division by zero", line)
                PhpInt(a / b)
            }
            "rand", "mt_rand" -> {
                val min = args.getOrNull(0)?.toPhpLong() ?: 0L
                val max = args.getOrNull(1)?.toPhpLong() ?: Int.MAX_VALUE.toLong()
                if (min >= max) PhpInt(min) else PhpInt(Random.nextLong(min, max + 1))
            }

            // Arrays & Types
            "count", "sizeof" -> {
                val v = args.getOrNull(0)
                if (v is PhpArray) PhpInt(v.entries.size.toLong()) else PhpInt(if (v == null || v is PhpNull) 0L else 1L)
            }
            "is_array" -> PhpBool(args.getOrNull(0) is PhpArray)
            "is_string" -> PhpBool(args.getOrNull(0) is PhpString)
            "is_int", "is_integer" -> PhpBool(args.getOrNull(0) is PhpInt)
            "is_float", "is_double" -> PhpBool(args.getOrNull(0) is PhpFloat)
            "is_bool" -> PhpBool(args.getOrNull(0) is PhpBool)
            "is_null" -> PhpBool(args.getOrNull(0) == null || args.getOrNull(0) === PhpNull)
            "is_numeric" -> {
                val v = args.getOrNull(0)
                PhpBool(v is PhpInt || v is PhpFloat || (v is PhpString && v.value.trim().toDoubleOrNull() != null))
            }
            "in_array" -> {
                val needle = args.getOrNull(0) ?: PhpNull
                val arr = args.getOrNull(1) as? PhpArray ?: return PhpBool(false)
                val strict = args.getOrNull(2)?.toPhpBool() == true
                PhpBool(arr.entries.values.any { if (strict) PhpOps.strictEquals(it, needle) else PhpOps.looseEquals(it, needle) })
            }
            "array_key_exists" -> {
                val key = args.getOrNull(0) ?: PhpNull
                val arr = args.getOrNull(1) as? PhpArray ?: return PhpBool(false)
                PhpBool(arr.containsKey(key))
            }
            "array_keys" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                PhpArray.ofList(arr.entries.keys.map { k -> k.toLongOrNull()?.let { PhpInt(it) } ?: PhpString(k) })
            }
            "array_values" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                PhpArray.ofList(arr.entries.values.map { it.copyValue() })
            }
            "array_reverse" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                val preserveKeys = args.getOrNull(1)?.toPhpBool() == true
                val out = PhpArray()
                val reversed = arr.entries.entries.toList().asReversed()
                for ((k, v) in reversed) {
                    if (preserveKeys || k.toLongOrNull() == null) {
                        out.entries[k] = v.copyValue()
                    } else {
                        out.set(null, v.copyValue())
                    }
                }
                out
            }
            "array_merge" -> {
                val out = PhpArray()
                for (arg in args) {
                    val arr = arg as? PhpArray ?: continue
                    for ((k, v) in arr.entries) {
                        if (k.toLongOrNull() != null) {
                            out.set(null, v.copyValue())
                        } else {
                            out.entries[k] = v.copyValue()
                        }
                    }
                }
                out
            }
            "array_slice" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                val offsetRaw = args.getOrNull(1)?.toPhpLong()?.toInt() ?: 0
                val list = arr.entries.entries.toList()
                val start = (if (offsetRaw < 0) list.size + offsetRaw else offsetRaw).coerceIn(0, list.size)
                val lenArg = args.getOrNull(2)?.toPhpLong()?.toInt()
                val end = if (lenArg == null) list.size else (if (lenArg < 0) list.size + lenArg else start + lenArg).coerceIn(start, list.size)
                val out = PhpArray()
                for (i in start until end) {
                    val (k, v) = list[i]
                    if (k.toLongOrNull() == null) out.entries[k] = v.copyValue() else out.set(null, v.copyValue())
                }
                out
            }
            "array_sum" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return PhpInt(0)
                var hasFloat = false
                var sumD = 0.0
                var sumL = 0L
                for (v in arr.entries.values) {
                    if (v.isFloatLike()) hasFloat = true
                    sumD += v.toPhpDouble()
                    sumL += v.toPhpLong()
                }
                if (hasFloat) PhpFloat(sumD) else PhpInt(sumL)
            }
            "array_map" -> {
                val cb = args.getOrNull(0) ?: return PhpArray()
                val arr = args.getOrNull(1) as? PhpArray ?: return PhpArray()
                val out = PhpArray()
                for ((k, v) in arr.entries) {
                    val mapped = host.invokeCallable(cb, listOf(v), line)
                    out.entries[k] = mapped
                    val ik = k.toLongOrNull()
                    if (ik != null && ik >= out.nextIntKey) out.nextIntKey = ik + 1L
                }
                out
            }
            "array_filter" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                val cb = args.getOrNull(1)
                val out = PhpArray()
                for ((k, v) in arr.entries) {
                    val keep = if (cb != null) host.invokeCallable(cb, listOf(v), line).toPhpBool() else v.toPhpBool()
                    if (keep) {
                        out.entries[k] = v.copyValue()
                        val ik = k.toLongOrNull()
                        if (ik != null && ik >= out.nextIntKey) out.nextIntKey = ik + 1L
                    }
                }
                out
            }
            "array_reduce" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return args.getOrNull(2) ?: PhpNull
                val cb = args.getOrNull(1) ?: return args.getOrNull(2) ?: PhpNull
                var acc = args.getOrNull(2) ?: PhpNull
                for (v in arr.entries.values) {
                    acc = host.invokeCallable(cb, listOf(acc, v), line)
                }
                acc
            }
            "array_search" -> {
                val needle = args.getOrNull(0) ?: PhpNull
                val arr = args.getOrNull(1) as? PhpArray ?: return PhpBool(false)
                val strict = args.getOrNull(2)?.toPhpBool() == true
                for ((k, v) in arr.entries) {
                    val matched = if (strict) PhpOps.strictEquals(v, needle) else PhpOps.looseEquals(v, needle)
                    if (matched) {
                        return k.toLongOrNull()?.let { PhpInt(it) } ?: PhpString(k)
                    }
                }
                PhpBool(false)
            }
            "array_unique" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                val seen = HashSet<String>()
                val out = PhpArray()
                for ((k, v) in arr.entries) {
                    val marker = v.toPhpString()
                    if (seen.add(marker)) {
                        out.entries[k] = v.copyValue()
                        val ik = k.toLongOrNull()
                        if (ik != null && ik >= out.nextIntKey) out.nextIntKey = ik + 1L
                    }
                }
                out
            }
            "array_flip" -> {
                val arr = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                val out = PhpArray()
                for ((k, v) in arr.entries) {
                    if (v is PhpInt || v is PhpString) {
                        val newKey = PhpArray.keyToString(v)
                        val newVal = k.toLongOrNull()?.let { PhpInt(it) } ?: PhpString(k)
                        out.entries[newKey] = newVal
                        val ik = newKey.toLongOrNull()
                        if (ik != null && ik >= out.nextIntKey) out.nextIntKey = ik + 1L
                    }
                }
                out
            }
            "array_diff" -> {
                val first = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                val others = args.drop(1).mapNotNull { it as? PhpArray }
                val out = PhpArray()
                for ((k, v) in first.entries) {
                    val inAnyOther = others.any { other ->
                        other.entries.values.any { ov -> v.toPhpString() == ov.toPhpString() }
                    }
                    if (!inAnyOther) {
                        out.entries[k] = v.copyValue()
                        val ik = k.toLongOrNull()
                        if (ik != null && ik >= out.nextIntKey) out.nextIntKey = ik + 1L
                    }
                }
                out
            }
            "array_intersect" -> {
                val first = args.getOrNull(0) as? PhpArray ?: return PhpArray()
                val others = args.drop(1).mapNotNull { it as? PhpArray }
                if (others.isEmpty()) return first.copyValue()
                val out = PhpArray()
                for ((k, v) in first.entries) {
                    val inAllOthers = others.all { other ->
                        other.entries.values.any { ov -> v.toPhpString() == ov.toPhpString() }
                    }
                    if (inAllOthers) {
                        out.entries[k] = v.copyValue()
                        val ik = k.toLongOrNull()
                        if (ik != null && ik >= out.nextIntKey) out.nextIntKey = ik + 1L
                    }
                }
                out
            }
            "range" -> {
                val startVal = args.getOrNull(0) ?: PhpInt(0)
                val endVal = args.getOrNull(1) ?: PhpInt(0)
                val stepVal = (args.getOrNull(2)?.toPhpLong() ?: 1L).coerceAtLeast(1L)
                val s = startVal.toPhpLong()
                val e = endVal.toPhpLong()
                val out = PhpArray()
                var count = 0
                if (s <= e) {
                    var cur = s
                    while (cur <= e && count < 1000) {
                        out.set(null, PhpInt(cur))
                        cur += stepVal
                        count++
                    }
                } else {
                    var cur = s
                    while (cur >= e && count < 1000) {
                        out.set(null, PhpInt(cur))
                        cur -= stepVal
                        count++
                    }
                }
                out
            }

            // Conversions, JSON, Encoding & Constants
            "intval" -> PhpInt(args.getOrNull(0)?.toPhpLong() ?: 0L)
            "floatval", "doubleval" -> PhpFloat(args.getOrNull(0)?.toPhpDouble() ?: 0.0)
            "strval" -> PhpString(args.getOrNull(0)?.toPhpString().orEmpty())
            "boolval" -> PhpBool(args.getOrNull(0)?.toPhpBool() == true)
            "json_encode" -> {
                val value = args.getOrNull(0) ?: PhpNull
                val flags = args.getOrNull(1)?.toPhpLong()?.toInt() ?: 0
                PhpString(toJson(value, flags))
            }
            "json_decode" -> fromJson(args.getOrNull(0)?.toPhpString() ?: "")
            "base64_encode" -> {
                val s = args.getOrNull(0)?.toPhpString() ?: ""
                PhpString(encodeBase64(s.toByteArray(StandardCharsets.UTF_8)))
            }
            "base64_decode" -> {
                val s = args.getOrNull(0)?.toPhpString() ?: ""
                val decoded = decodeBase64(s)?.let { String(it, StandardCharsets.UTF_8) }
                if (decoded != null) PhpString(decoded) else PhpBool(false)
            }
            "urlencode" -> PhpString(URLEncoder.encode(args.getOrNull(0)?.toPhpString() ?: "", "UTF-8"))
            "urldecode" -> PhpString(URLDecoder.decode(args.getOrNull(0)?.toPhpString() ?: "", "UTF-8"))
            "md5" -> PhpString(hashHex("MD5", args.getOrNull(0)?.toPhpString() ?: ""))
            "sha1" -> PhpString(hashHex("SHA-1", args.getOrNull(0)?.toPhpString() ?: ""))
            "define" -> {
                val constName = args.getOrNull(0)?.toPhpString()?.trim().orEmpty()
                val valToSet = args.getOrNull(1) ?: PhpNull
                if (constName.isNotEmpty()) {
                    host.setConstant(constName, valToSet)
                    PhpBool(true)
                } else {
                    PhpBool(false)
                }
            }

            // Debug
            "error_log" -> {
                val msg = args.getOrNull(0)?.toPhpString() ?: ""
                host.log(msg)
                PhpBool(true)
            }
            "print_r" -> {
                val target = args.getOrNull(0) ?: PhpNull
                val returnFlag = args.getOrNull(1)?.toPhpBool() == true
                val formatted = formatPrintR(target, 0)
                if (returnFlag) PhpString(formatted) else {
                    host.appendOutput(formatted)
                    PhpBool(true)
                }
            }
            "var_dump" -> {
                val dump = args.joinToString("\n") { formatVarDump(it, 0) }
                host.appendOutput(dump)
                PhpNull
            }

            else -> null
        }
    }

    private fun phpSubstr(s: String, startRaw: Int, lenRaw: Int?): String {
        if (s.isEmpty()) return ""
        val start = (if (startRaw < 0) s.length + startRaw else startRaw).coerceIn(0, s.length)
        val end = when {
            lenRaw == null -> s.length
            lenRaw < 0 -> (s.length + lenRaw).coerceIn(start, s.length)
            else -> (start + lenRaw).coerceIn(start, s.length)
        }
        return s.substring(start, end)
    }

    private fun phpStrReplace(args: List<PhpVal>, ignoreCase: Boolean): PhpVal {
        val search = args.getOrNull(0)?.toPhpString() ?: ""
        val replace = args.getOrNull(1)?.toPhpString() ?: ""
        val subject = args.getOrNull(2)?.toPhpString() ?: ""
        if (search.isEmpty()) return PhpString(subject)
        return PhpString(subject.replace(search, replace, ignoreCase = ignoreCase))
    }

    private fun phpSprintf(fmt: String, args: List<PhpVal>): String {
        val out = StringBuilder()
        var i = 0
        var argIdx = 0
        while (i < fmt.length) {
            val ch = fmt[i]
            if (ch != '%' || i + 1 >= fmt.length) {
                out.append(ch)
                i++
                continue
            }
            if (fmt[i + 1] == '%') {
                out.append('%')
                i += 2
                continue
            }
            var j = i + 1
            while (j < fmt.length && fmt[j] in "0+- #.0123456789") j++
            if (j >= fmt.length) {
                out.append(ch)
                i++
                continue
            }
            val spec = fmt[j]
            val flags = fmt.substring(i + 1, j)
            val v = args.getOrNull(argIdx++) ?: PhpNull
            val formatted = when (spec) {
                'd', 'i' -> runCatching { String.format(Locale.US, "%${flags}d", v.toPhpLong()) }.getOrElse { v.toPhpLong().toString() }
                'f', 'F' -> runCatching { String.format(Locale.US, "%${flags}f", v.toPhpDouble()) }.getOrElse { v.toPhpDouble().toString() }
                's' -> runCatching { String.format(Locale.US, "%${flags}s", v.toPhpString()) }.getOrElse { v.toPhpString() }
                'x' -> v.toPhpLong().toString(16)
                'X' -> v.toPhpLong().toString(16).uppercase(Locale.US)
                else -> "%$flags$spec"
            }
            out.append(formatted)
            i = j + 1
        }
        return out.toString()
    }

    private fun phpRegexToKotlin(pattern: String): Regex? {
        if (pattern.length < 2) return null
        val delim = pattern[0]
        val lastIdx = pattern.lastIndexOf(delim)
        if (lastIdx <= 0) return runCatching { Regex(pattern) }.getOrNull()
        val body = pattern.substring(1, lastIdx)
        val mods = pattern.substring(lastIdx + 1)
        val options = buildSet {
            if ('i' in mods) add(RegexOption.IGNORE_CASE)
            if ('m' in mods) add(RegexOption.MULTILINE)
            if ('s' in mods) add(RegexOption.DOT_MATCHES_ALL)
        }
        return runCatching { Regex(body, options) }.getOrNull()
    }

    private fun formatPhpDate(format: String, millis: Long, tzId: String): String {
        val tz = TimeZone.getTimeZone(tzId)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = millis }
        val year = cal.get(Calendar.YEAR)
        val month1 = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val hour12 = ((hour24 + 11) % 12) + 1
        val min = cal.get(Calendar.MINUTE)
        val sec = cal.get(Calendar.SECOND)
        val dowSun0 = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sun..6=Sat
        val dowIso = if (dowSun0 == 0) 7 else dowSun0

        val ruDaysShort = arrayOf("Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")
        val ruDaysLong = arrayOf("Воскресенье", "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота")
        val ruMonthsShort = arrayOf("янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")
        val ruMonthsLong = arrayOf("Январь", "Февраль", "Март", "Апрель", "Май", "Июнь", "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь")

        val out = StringBuilder()
        var i = 0
        while (i < format.length) {
            val c = format[i]
            if (c == '\\' && i + 1 < format.length) {
                out.append(format[i + 1])
                i += 2
                continue
            }
            when (c) {
                'Y' -> out.append(year.toString().padStart(4, '0'))
                'y' -> out.append((year % 100).toString().padStart(2, '0'))
                'm' -> out.append(month1.toString().padStart(2, '0'))
                'n' -> out.append(month1)
                'd' -> out.append(day.toString().padStart(2, '0'))
                'j' -> out.append(day)
                'H' -> out.append(hour24.toString().padStart(2, '0'))
                'G' -> out.append(hour24)
                'h' -> out.append(hour12.toString().padStart(2, '0'))
                'g' -> out.append(hour12)
                'i' -> out.append(min.toString().padStart(2, '0'))
                's' -> out.append(sec.toString().padStart(2, '0'))
                'A' -> out.append(if (hour24 < 12) "AM" else "PM")
                'a' -> out.append(if (hour24 < 12) "am" else "pm")
                'w' -> out.append(dowSun0)
                'N' -> out.append(dowIso)
                'D' -> out.append(ruDaysShort[dowSun0])
                'l' -> out.append(ruDaysLong[dowSun0])
                'M' -> out.append(ruMonthsShort[month1 - 1])
                'F' -> out.append(ruMonthsLong[month1 - 1])
                't' -> out.append(cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                'z' -> out.append(cal.get(Calendar.DAY_OF_YEAR) - 1)
                'W' -> out.append(cal.get(Calendar.WEEK_OF_YEAR).toString().padStart(2, '0'))
                'L' -> out.append(if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) "1" else "0")
                'U' -> out.append(millis / 1000L)
                'c' -> out.append(SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply { timeZone = tz }.format(Date(millis)))
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    private fun parseStrToTime(raw: String, baseSec: Long, tzId: String): Long? {
        if (raw.isEmpty()) return null
        val lower = raw.lowercase(Locale.US)
        if (lower == "now") return baseSec
        val tz = TimeZone.getTimeZone(tzId)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = baseSec * 1000L }
        if (lower == "today" || lower == "tomorrow" || lower == "yesterday") {
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            if (lower == "tomorrow") cal.add(Calendar.DAY_OF_YEAR, 1)
            if (lower == "yesterday") cal.add(Calendar.DAY_OF_YEAR, -1)
            return cal.timeInMillis / 1000L
        }
        val relMatch = Regex("^([+-]?\\d+)\\s*(second|seconds|minute|minutes|hour|hours|day|days|week|weeks|month|months|year|years)$").find(lower)
        if (relMatch != null) {
            val amount = relMatch.groupValues[1].toIntOrNull() ?: return null
            val field = when (relMatch.groupValues[2].trimEnd('s')) {
                "second" -> Calendar.SECOND
                "minute" -> Calendar.MINUTE
                "hour" -> Calendar.HOUR_OF_DAY
                "day" -> Calendar.DAY_OF_YEAR
                "week" -> Calendar.WEEK_OF_YEAR
                "month" -> Calendar.MONTH
                "year" -> Calendar.YEAR
                else -> return null
            }
            cal.add(field, amount)
            return cal.timeInMillis / 1000L
        }
        val patterns = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd", "dd.MM.yyyy HH:mm", "dd.MM.yyyy")
        for (p in patterns) {
            val parsed = runCatching { SimpleDateFormat(p, Locale.US).apply { timeZone = tz }.parse(raw) }.getOrNull()
            if (parsed != null) return parsed.time / 1000L
        }
        return null
    }

    private fun toJson(v: PhpVal, flags: Int = 0, indentLevel: Int = 0): String {
        val pretty = (flags and JSON_PRETTY_PRINT) != 0
        val numericCheck = (flags and JSON_NUMERIC_CHECK) != 0
        return when (v) {
            PhpNull -> "null"
            is PhpBool -> if (v.value) "true" else "false"
            is PhpInt -> v.value.toString()
            is PhpFloat -> v.toPhpString()
            is PhpString -> {
                if (numericCheck) {
                    val trimmed = v.value.trim()
                    if (trimmed.isNotEmpty()) {
                        trimmed.toLongOrNull()?.let { return it.toString() }
                        val d = trimmed.toDoubleOrNull()
                        if (d != null && d.isFinite()) return trimmed
                    }
                }
                "\"${escapeJsonString(v.value, flags)}\""
            }
            is PhpCallable -> "null"
            is PhpObject -> {
                if (v.properties.isEmpty()) "{}" else {
                    val pad = if (pretty) "    ".repeat(indentLevel + 1) else ""
                    val closePad = if (pretty) "    ".repeat(indentLevel) else ""
                    val sep = if (pretty) ",\n" else ","
                    val colon = if (pretty) ": " else ":"
                    val open = if (pretty) "{\n" else "{"
                    val close = if (pretty) "\n$closePad}" else "}"
                    v.properties.entries.joinToString(prefix = open, postfix = close, separator = sep) { (k, item) ->
                        "$pad\"${escapeJsonString(k, flags)}\"$colon${toJson(item, flags, indentLevel + 1)}"
                    }
                }
            }
            is PhpArray -> {
                if (v.entries.isEmpty()) return "[]"
                val isList = v.entries.keys.withIndex().all { (idx, key) -> key == idx.toString() }
                val pad = if (pretty) "    ".repeat(indentLevel + 1) else ""
                val closePad = if (pretty) "    ".repeat(indentLevel) else ""
                val sep = if (pretty) ",\n" else ","
                val colon = if (pretty) ": " else ":"
                if (isList) {
                    val open = if (pretty) "[\n" else "["
                    val close = if (pretty) "\n$closePad]" else "]"
                    v.entries.values.joinToString(prefix = open, postfix = close, separator = sep) {
                        "$pad${toJson(it, flags, indentLevel + 1)}"
                    }
                } else {
                    val open = if (pretty) "{\n" else "{"
                    val close = if (pretty) "\n$closePad}" else "}"
                    v.entries.entries.joinToString(prefix = open, postfix = close, separator = sep) { (k, item) ->
                        "$pad\"${escapeJsonString(k, flags)}\"$colon${toJson(item, flags, indentLevel + 1)}"
                    }
                }
            }
        }
    }

    private fun escapeJsonString(s: String, flags: Int = 0): String = buildString {
        val unescapedUnicode = (flags and JSON_UNESCAPED_UNICODE) != 0
        val unescapedSlashes = (flags and JSON_UNESCAPED_SLASHES) != 0
        for (c in s) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '/' -> if (unescapedSlashes) append('/') else append("\\/")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    val code = c.code
                    if (code < 0x20 || (!unescapedUnicode && code > 0x7F)) {
                        append("\\u").append(code.toString(16).padStart(4, '0'))
                    } else {
                        append(c)
                    }
                }
            }
        }
    }

    private fun fromJson(raw: String): PhpVal {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return PhpNull
        return runCatching { MiniJsonReader(trimmed).readTopLevel() }.getOrDefault(PhpNull)
    }

    private class MiniJsonReader(private val src: String) {
        private var idx = 0

        fun readTopLevel(): PhpVal {
            skipWs()
            val v = readValue()
            skipWs()
            return if (idx == src.length) v else PhpNull
        }

        private fun skipWs() {
            while (idx < src.length && src[idx].isWhitespace()) idx++
        }

        private fun readValue(): PhpVal {
            skipWs()
            if (idx >= src.length) error("EOF")
            return when (src[idx]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> PhpString(readString())
                't' -> { expect("true"); PhpBool(true) }
                'f' -> { expect("false"); PhpBool(false) }
                'n' -> { expect("null"); PhpNull }
                else -> readNumber()
            }
        }

        private fun readObject(): PhpArray {
            idx++ // {
            val out = PhpArray()
            skipWs()
            if (idx < src.length && src[idx] == '}') {
                idx++
                return out
            }
            while (idx < src.length) {
                skipWs()
                val key = readString()
                skipWs()
                if (idx >= src.length || src[idx] != ':') error("Expected ':'")
                idx++
                out.entries[key] = readValue()
                skipWs()
                if (idx < src.length && src[idx] == ',') {
                    idx++
                } else {
                    break
                }
            }
            skipWs()
            if (idx >= src.length || src[idx] != '}') error("Expected '}'")
            idx++
            return out
        }

        private fun readArray(): PhpArray {
            idx++ // [
            val out = PhpArray()
            skipWs()
            if (idx < src.length && src[idx] == ']') {
                idx++
                return out
            }
            while (idx < src.length) {
                out.set(null, readValue())
                skipWs()
                if (idx < src.length && src[idx] == ',') {
                    idx++
                } else {
                    break
                }
            }
            skipWs()
            if (idx >= src.length || src[idx] != ']') error("Expected ']'")
            idx++
            return out
        }

        private fun readString(): String {
            if (idx >= src.length || src[idx] != '"') error("Expected '\"'")
            idx++
            val sb = StringBuilder()
            while (idx < src.length) {
                val c = src[idx++]
                if (c == '"') return sb.toString()
                if (c == '\\') {
                    if (idx >= src.length) error("Unterminated escape")
                    when (val esc = src[idx++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (idx + 4 > src.length) error("Bad unicode escape")
                            val hex = src.substring(idx, idx + 4)
                            sb.append(hex.toInt(16).toChar())
                            idx += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun expect(lit: String) {
            if (!src.regionMatches(idx, lit, 0, lit.length)) error("Expected $lit")
            idx += lit.length
        }

        private fun readNumber(): PhpVal {
            val start = idx
            if (src[idx] == '-') idx++
            while (idx < src.length && src[idx].isDigit()) idx++
            var isFloat = false
            if (idx < src.length && src[idx] == '.') {
                isFloat = true
                idx++
                while (idx < src.length && src[idx].isDigit()) idx++
            }
            if (idx < src.length && (src[idx] == 'e' || src[idx] == 'E')) {
                isFloat = true
                idx++
                if (idx < src.length && (src[idx] == '+' || src[idx] == '-')) idx++
                while (idx < src.length && src[idx].isDigit()) idx++
            }
            val token = src.substring(start, idx)
            if (token.isEmpty()) error("Bad number")
            return if (isFloat) PhpFloat(token.toDouble()) else PhpInt(token.toLong())
        }
    }

    private fun hashHex(algo: String, input: String): String {
        val bytes = MessageDigest.getInstance(algo).digest(input.toByteArray(StandardCharsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun formatPrintR(v: PhpVal, indent: Int): String = when (v) {
        is PhpArray -> buildString {
            val pad = "    ".repeat(indent)
            append("Array\n").append(pad).append("(\n")
            for ((k, item) in v.entries) {
                append(pad).append("    [").append(k).append("] => ")
                append(formatPrintR(item, indent + 2)).append('\n')
            }
            append(pad).append(")")
        }
        is PhpObject -> buildString {
            val pad = "    ".repeat(indent)
            append("${v.className} Object\n").append(pad).append("(\n")
            for ((k, item) in v.properties) {
                append(pad).append("    [").append(k).append("] => ")
                append(formatPrintR(item, indent + 2)).append('\n')
            }
            append(pad).append(")")
        }
        is PhpBool -> if (v.value) "1" else ""
        else -> v.toPhpString()
    }

    private fun formatVarDump(v: PhpVal, indent: Int): String {
        val pad = "  ".repeat(indent)
        return when (v) {
            PhpNull -> "${pad}NULL"
            is PhpBool -> "${pad}bool(${v.value})"
            is PhpInt -> "${pad}int(${v.value})"
            is PhpFloat -> "${pad}float(${v.toPhpString()})"
            is PhpString -> "${pad}string(${v.value.length}) \"${v.value}\""
            is PhpCallable -> "${pad}object(Closure)"
            is PhpObject -> buildString {
                append("${pad}object(${v.className})#${v.properties.size} {\n")
                for ((k, item) in v.properties) {
                    append("$pad  [\"$k\"]=>\n")
                    append(formatVarDump(item, indent + 1)).append('\n')
                }
                append("$pad}")
            }
            is PhpArray -> buildString {
                append("${pad}array(${v.entries.size}) {\n")
                for ((k, item) in v.entries) {
                    val keyRepr = if (k.toLongOrNull() != null) "[$k]" else "[\"$k\"]"
                    append("$pad  $keyRepr=>\n")
                    append(formatVarDump(item, indent + 1)).append('\n')
                }
                append("$pad}")
            }
        }
    }

    private val BASE64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun encodeBase64(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val out = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(BASE64_CHARS[(triple ushr 18) and 0x3F])
            out.append(BASE64_CHARS[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) BASE64_CHARS[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) BASE64_CHARS[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    private fun decodeBase64(input: String): ByteArray? {
        val cleaned = input.filter { !it.isWhitespace() }
        if (cleaned.isEmpty()) return ByteArray(0)
        if (cleaned.length % 4 != 0) return null
        val out = ArrayList<Byte>((cleaned.length / 4) * 3)
        var i = 0
        while (i < cleaned.length) {
            val c0 = BASE64_CHARS.indexOf(cleaned[i])
            val c1 = BASE64_CHARS.indexOf(cleaned[i + 1])
            val ch2 = cleaned[i + 2]
            val ch3 = cleaned[i + 3]
            val c2 = if (ch2 == '=') 0 else BASE64_CHARS.indexOf(ch2)
            val c3 = if (ch3 == '=') 0 else BASE64_CHARS.indexOf(ch3)
            if (c0 < 0 || c1 < 0 || (ch2 != '=' && c2 < 0) || (ch3 != '=' && c3 < 0)) return null
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out.add(((triple ushr 16) and 0xFF).toByte())
            if (ch2 != '=') out.add(((triple ushr 8) and 0xFF).toByte())
            if (ch3 != '=') out.add((triple and 0xFF).toByte())
            i += 4
        }
        return out.toByteArray()
    }
}
