package com.example.php

import kotlin.math.abs

class PhpRuntimeException(message: String, val line: Int = 0) : RuntimeException(message)

sealed interface PhpVal {
    fun toPhpBool(): Boolean
    fun toPhpString(): String
    fun toPhpLong(): Long
    fun toPhpDouble(): Double
    fun isFloatLike(): Boolean = this is PhpFloat
    fun copyValue(): PhpVal = this
}

data object PhpNull : PhpVal {
    override fun toPhpBool(): Boolean = false
    override fun toPhpString(): String = ""
    override fun toPhpLong(): Long = 0L
    override fun toPhpDouble(): Double = 0.0
}

data class PhpBool(val value: Boolean) : PhpVal {
    override fun toPhpBool(): Boolean = value
    override fun toPhpString(): String = if (value) "1" else ""
    override fun toPhpLong(): Long = if (value) 1L else 0L
    override fun toPhpDouble(): Double = if (value) 1.0 else 0.0
}

data class PhpInt(val value: Long) : PhpVal {
    override fun toPhpBool(): Boolean = value != 0L
    override fun toPhpString(): String = value.toString()
    override fun toPhpLong(): Long = value
    override fun toPhpDouble(): Double = value.toDouble()
}

data class PhpFloat(val value: Double) : PhpVal {
    override fun toPhpBool(): Boolean = value != 0.0 && !value.isNaN()
    override fun toPhpString(): String = when {
        value.isNaN() -> "NAN"
        value.isInfinite() -> if (value > 0) "INF" else "-INF"
        value % 1.0 == 0.0 && abs(value) < 1e15 -> value.toLong().toString()
        else -> value.toString()
    }
    override fun toPhpLong(): Long = if (value.isFinite()) value.toLong() else 0L
    override fun toPhpDouble(): Double = value
}

data class PhpString(val value: String) : PhpVal {
    override fun toPhpBool(): Boolean = value.isNotEmpty() && value != "0"
    override fun toPhpString(): String = value
    override fun toPhpLong(): Long = parseLeadingNumber(value).toLong()
    override fun toPhpDouble(): Double = parseLeadingNumber(value)
    override fun isFloatLike(): Boolean {
        val trimmed = value.trim()
        return trimmed.contains('.') || trimmed.contains('e', ignoreCase = true)
    }

    companion object {
        fun parseLeadingNumber(raw: String): Double {
            val s = raw.trimStart()
            if (s.isEmpty()) return 0.0
            val match = Regex("^[+-]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?").find(s)
            return match?.value?.toDoubleOrNull() ?: 0.0
        }
    }
}

class PhpArray(
    val entries: LinkedHashMap<String, PhpVal> = linkedMapOf(),
    var nextIntKey: Long = 0L
) : PhpVal {
    override fun toPhpBool(): Boolean = entries.isNotEmpty()
    override fun toPhpString(): String = "Array"
    override fun toPhpLong(): Long = if (entries.isEmpty()) 0L else 1L
    override fun toPhpDouble(): Double = if (entries.isEmpty()) 0.0 else 1.0

    override fun copyValue(): PhpVal {
        val cloned = LinkedHashMap<String, PhpVal>(entries.size)
        for ((k, v) in entries) {
            cloned[k] = v.copyValue()
        }
        return PhpArray(cloned, nextIntKey)
    }

    fun get(key: PhpVal): PhpVal {
        val k = keyToString(key)
        return entries[k] ?: PhpNull
    }

    fun containsKey(key: PhpVal): Boolean = entries.containsKey(keyToString(key))

    fun set(key: PhpVal?, value: PhpVal) {
        if (key == null) {
            val k = nextIntKey.toString()
            entries[k] = value
            nextIntKey += 1L
        } else {
            val k = keyToString(key)
            entries[k] = value
            val intKey = k.toLongOrNull()
            if (intKey != null && intKey >= nextIntKey) {
                nextIntKey = intKey + 1L
            }
        }
    }

    fun remove(key: PhpVal) {
        entries.remove(keyToString(key))
    }

    companion object {
        fun keyToString(key: PhpVal): String = when (key) {
            is PhpInt -> key.value.toString()
            is PhpFloat -> key.toPhpLong().toString()
            is PhpBool -> if (key.value) "1" else "0"
            PhpNull -> ""
            else -> key.toPhpString()
        }

        fun ofList(values: List<PhpVal>): PhpArray {
            val arr = PhpArray()
            values.forEach { arr.set(null, it) }
            return arr
        }
    }
}

class PhpCallable(
    val name: String = "<closure>",
    val invoker: (List<PhpVal>) -> PhpVal
) : PhpVal {
    override fun toPhpBool(): Boolean = true
    override fun toPhpString(): String = name
    override fun toPhpLong(): Long = 1L
    override fun toPhpDouble(): Double = 1.0
}

class PhpObject(
    val className: String,
    val properties: MutableMap<String, PhpVal> = linkedMapOf()
) : PhpVal {
    override fun toPhpBool(): Boolean = true
    override fun toPhpString(): String =
        properties["message"]?.toPhpString()?.takeIf { it.isNotEmpty() } ?: "Object($className)"
    override fun toPhpLong(): Long = 1L
    override fun toPhpDouble(): Double = 1.0

    override fun copyValue(): PhpVal {
        val copied = LinkedHashMap<String, PhpVal>(properties.size)
        for ((k, v) in properties) {
            copied[k] = v.copyValue()
        }
        return PhpObject(className, copied)
    }
}

object PhpOps {
    fun strictEquals(a: PhpVal, b: PhpVal): Boolean = when {
        a === PhpNull && b === PhpNull -> true
        a is PhpBool && b is PhpBool -> a.value == b.value
        a is PhpInt && b is PhpInt -> a.value == b.value
        a is PhpFloat && b is PhpFloat -> a.value == b.value
        a is PhpString && b is PhpString -> a.value == b.value
        a is PhpArray && b is PhpArray -> {
            a.entries.size == b.entries.size &&
                a.entries.keys.toList() == b.entries.keys.toList() &&
                a.entries.all { (k, v) -> strictEquals(v, b.entries[k] ?: return@all false) }
        }
        else -> false
    }

    fun looseEquals(a: PhpVal, b: PhpVal): Boolean {
        if (a === PhpNull && b === PhpNull) return true
        if (a === PhpNull || b === PhpNull) {
            val other = if (a === PhpNull) b else a
            return !other.toPhpBool()
        }
        if (a is PhpBool || b is PhpBool) {
            return a.toPhpBool() == b.toPhpBool()
        }
        if (a is PhpArray && b is PhpArray) {
            return a.entries.size == b.entries.size &&
                a.entries.all { (k, v) -> b.entries.containsKey(k) && looseEquals(v, b.entries[k]!!) }
        }
        if (a is PhpArray || b is PhpArray) return false
        if (a is PhpString && b is PhpString) {
            val an = a.value.trim().toDoubleOrNull()
            val bn = b.value.trim().toDoubleOrNull()
            return if (an != null && bn != null) an == bn else a.value == b.value
        }
        if ((a is PhpInt || a is PhpFloat) && b is PhpString) {
            val bn = b.value.trim().toDoubleOrNull() ?: return false
            return a.toPhpDouble() == bn
        }
        if (a is PhpString && (b is PhpInt || b is PhpFloat)) {
            val an = a.value.trim().toDoubleOrNull() ?: return false
            return an == b.toPhpDouble()
        }
        return a.toPhpDouble() == b.toPhpDouble()
    }

    fun compare(a: PhpVal, b: PhpVal): Int {
        if (a is PhpString && b is PhpString) {
            val an = a.value.trim().toDoubleOrNull()
            val bn = b.value.trim().toDoubleOrNull()
            return if (an != null && bn != null) an.compareTo(bn) else a.value.compareTo(b.value)
        }
        if (a is PhpBool || b is PhpBool) {
            return a.toPhpBool().compareTo(b.toPhpBool())
        }
        return a.toPhpDouble().compareTo(b.toPhpDouble())
    }

    fun add(a: PhpVal, b: PhpVal): PhpVal {
        if (a is PhpArray && b is PhpArray) {
            val merged = a.copyValue() as PhpArray
            for ((k, v) in b.entries) {
                if (!merged.entries.containsKey(k)) {
                    merged.entries[k] = v.copyValue()
                    val ik = k.toLongOrNull()
                    if (ik != null && ik >= merged.nextIntKey) merged.nextIntKey = ik + 1L
                }
            }
            return merged
        }
        return if (a.isFloatLike() || b.isFloatLike()) {
            PhpFloat(a.toPhpDouble() + b.toPhpDouble())
        } else {
            PhpInt(a.toPhpLong() + b.toPhpLong())
        }
    }

    fun sub(a: PhpVal, b: PhpVal): PhpVal =
        if (a.isFloatLike() || b.isFloatLike()) {
            PhpFloat(a.toPhpDouble() - b.toPhpDouble())
        } else {
            PhpInt(a.toPhpLong() - b.toPhpLong())
        }

    fun mul(a: PhpVal, b: PhpVal): PhpVal =
        if (a.isFloatLike() || b.isFloatLike()) {
            PhpFloat(a.toPhpDouble() * b.toPhpDouble())
        } else {
            PhpInt(a.toPhpLong() * b.toPhpLong())
        }

    fun div(a: PhpVal, b: PhpVal, line: Int): PhpVal {
        val denom = b.toPhpDouble()
        if (denom == 0.0) throw PhpRuntimeException("Division by zero", line)
        val num = a.toPhpDouble()
        return if (!a.isFloatLike() && !b.isFloatLike() && b.toPhpLong() != 0L && a.toPhpLong() % b.toPhpLong() == 0L) {
            PhpInt(a.toPhpLong() / b.toPhpLong())
        } else {
            PhpFloat(num / denom)
        }
    }

    fun mod(a: PhpVal, b: PhpVal, line: Int): PhpVal {
        val denom = b.toPhpLong()
        if (denom == 0L) throw PhpRuntimeException("Modulo by zero", line)
        return PhpInt(a.toPhpLong() % denom)
    }

    fun pow(a: PhpVal, b: PhpVal): PhpVal {
        val res = Math.pow(a.toPhpDouble(), b.toPhpDouble())
        return if (!a.isFloatLike() && !b.isFloatLike() && b.toPhpLong() >= 0L && res % 1.0 == 0.0 && abs(res) < 9e15) {
            PhpInt(res.toLong())
        } else {
            PhpFloat(res)
        }
    }
}
