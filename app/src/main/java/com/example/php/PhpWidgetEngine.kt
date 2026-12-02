package com.example.php

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone

data class PhpRenderResult(
    val renderedHtml: String,
    val logs: List<String> = emptyList(),
    val error: String? = null,
    val updatedState: Map<String, String> = emptyMap(),
    val fromCache: Boolean = false
)

object PhpWidgetEngine {

    private const val MAX_STEPS = 25_000
    private const val MAX_CALL_DEPTH = 64
    private const val MAX_OUTPUT_CHARS = 256 * 1024
    private const val MAX_CACHE_ENTRIES = 32

    private val executionCache: MutableMap<String, PhpRenderResult> = object : LinkedHashMap<String, PhpRenderResult>(
        MAX_CACHE_ENTRIES,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PhpRenderResult>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    @Synchronized
    fun clearCache() {
        executionCache.clear()
    }

    @Synchronized
    fun cacheSize(): Int = executionCache.size

    fun execute(
        phpCode: String,
        htmlCode: String,
        widgetTitle: String = "",
        widgetSize: String = "",
        initialState: Map<String, String> = emptyMap(),
        autoescape: Boolean = true,
        useCache: Boolean = true
    ): PhpRenderResult {
        if (phpCode.isBlank() && !htmlCode.contains("<?")) {
            return PhpRenderResult(
                renderedHtml = htmlCode,
                updatedState = initialState
            )
        }

        val cacheKey = if (useCache) {
            computeExecutionHash(phpCode, htmlCode, widgetTitle, widgetSize, autoescape, initialState)
        } else {
            null
        }
        if (cacheKey != null) {
            val cached = synchronized(this) { executionCache[cacheKey] }
            if (cached != null) {
                return cached.copy(fromCache = true)
            }
        }

        val interpreter = Interpreter(
            widgetTitle = widgetTitle,
            widgetSize = widgetSize,
            initialState = initialState,
            autoescape = autoescape
        )
        return try {
            var phpOutput = ""
            if (phpCode.isNotBlank()) {
                val startInPhp = !phpCode.contains("<?php", ignoreCase = true) && !phpCode.contains("<?=")
                val tokens = PhpLexer.tokenizeTemplate(phpCode, startInPhpMode = startInPhp)
                val stmts = PhpParser(tokens).parseProgram()
                interpreter.runProgram(stmts)
                phpOutput = interpreter.takeOutput()
            }

            val htmlOutput = if (htmlCode.isNotBlank()) {
                val tokens = PhpLexer.tokenizeTemplate(htmlCode, startInPhpMode = false)
                val stmts = PhpParser(tokens).parseProgram()
                interpreter.runProgram(stmts)
                interpreter.takeOutput()
            } else {
                ""
            }

            val combined = when {
                htmlOutput.contains("{{php_output}}") -> htmlOutput.replace("{{php_output}}", phpOutput)
                htmlOutput.contains("<!-- php -->") -> htmlOutput.replace("<!-- php -->", phpOutput)
                phpOutput.isNotEmpty() && htmlOutput.isNotEmpty() -> "$phpOutput\n$htmlOutput"
                phpOutput.isNotEmpty() -> phpOutput
                else -> htmlOutput
            }

            val result = PhpRenderResult(
                renderedHtml = combined,
                logs = interpreter.logs.toList(),
                error = null,
                updatedState = interpreter.extractWidgetState(),
                fromCache = false
            )
            if (cacheKey != null && !interpreter.usesDynamicClockOrRandom) {
                synchronized(this) {
                    executionCache[cacheKey] = result
                }
            }
            result
        } catch (t: ControlSignal.Thrown) {
            val partialOutput = interpreter.takeOutput()
            val msg = t.exception.properties["message"]?.toPhpString().orEmpty()
            val errMsg = if (t.throwLine > 0) {
                "PHP ошибка (строка ${t.throwLine}): Uncaught ${t.exception.className}: $msg"
            } else {
                "PHP ошибка: Uncaught ${t.exception.className}: $msg"
            }
            PhpRenderResult(
                renderedHtml = partialOutput.ifBlank { htmlCode },
                logs = interpreter.logs.toList(),
                error = errMsg,
                updatedState = interpreter.extractWidgetState()
            )
        } catch (e: PhpRuntimeException) {
            val partialOutput = interpreter.takeOutput()
            val errMsg = if (e.line > 0) "PHP ошибка (строка ${e.line}): ${e.message}" else "PHP ошибка: ${e.message}"
            PhpRenderResult(
                renderedHtml = partialOutput.ifBlank { htmlCode },
                logs = interpreter.logs.toList(),
                error = errMsg,
                updatedState = interpreter.extractWidgetState()
            )
        } catch (e: Exception) {
            val partialOutput = interpreter.takeOutput()
            val errMsg = "PHP ошибка: ${e.message ?: "неизвестная ошибка"}"
            PhpRenderResult(
                renderedHtml = partialOutput.ifBlank { htmlCode },
                logs = interpreter.logs.toList(),
                error = errMsg,
                updatedState = interpreter.extractWidgetState()
            )
        }
    }

    private fun computeExecutionHash(
        phpCode: String,
        htmlCode: String,
        widgetTitle: String,
        widgetSize: String,
        autoescape: Boolean,
        initialState: Map<String, String>
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun feed(label: String, value: String) {
            digest.update(label.toByteArray(StandardCharsets.UTF_8))
            digest.update(0)
            digest.update(value.toByteArray(StandardCharsets.UTF_8))
            digest.update(0)
        }
        feed("php", phpCode)
        feed("html", htmlCode)
        feed("title", widgetTitle)
        feed("size", widgetSize)
        feed("esc", autoescape.toString())
        for (k in initialState.keys.sorted()) {
            feed("st:$k", initialState[k].orEmpty())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#039;")

    private sealed class ControlSignal(val levels: Int = 1) : Throwable() {
        class Break(levels: Int = 1) : ControlSignal(levels)
        class Continue(levels: Int = 1) : ControlSignal(levels)
        class Return(val value: PhpVal) : ControlSignal(1)
        class Thrown(val exception: PhpObject, val throwLine: Int) : ControlSignal(1)
    }

    private class Scope(val vars: MutableMap<String, PhpVal> = linkedMapOf()) {
        val globalsLinked = mutableSetOf<String>()
    }

    private data class UserFunction(
        val params: List<PhpParam>,
        val body: BlockStmt,
        val capturedVars: Map<String, PhpVal>
    )

    private class Interpreter(
        widgetTitle: String,
        widgetSize: String,
        initialState: Map<String, String>,
        private val autoescape: Boolean
    ) : PhpBuiltins.Host {

        private val globalScope = Scope()
        private val scopes = ArrayDeque<Scope>().apply { addLast(globalScope) }
        private val functions = linkedMapOf<String, UserFunction>()
        private val constants = linkedMapOf<String, PhpVal>()
        private val output = StringBuilder()
        val logs = mutableListOf<String>()

        override var timeZoneId: String = TimeZone.getDefault().id
        private var stepCount = 0
        private var callDepth = 0
        var usesDynamicClockOrRandom: Boolean = false

        init {
            val nowSec = System.currentTimeMillis() / 1000L
            constants["PHP_EOL"] = PhpString("\n")
            constants["M_PI"] = PhpFloat(Math.PI)
            constants["PHP_INT_MAX"] = PhpInt(Long.MAX_VALUE)
            constants["STR_PAD_LEFT"] = PhpInt(0L)
            constants["STR_PAD_RIGHT"] = PhpInt(1L)
            constants["JSON_NUMERIC_CHECK"] = PhpInt(PhpBuiltins.JSON_NUMERIC_CHECK.toLong())
            constants["JSON_UNESCAPED_SLASHES"] = PhpInt(PhpBuiltins.JSON_UNESCAPED_SLASHES.toLong())
            constants["JSON_PRETTY_PRINT"] = PhpInt(PhpBuiltins.JSON_PRETTY_PRINT.toLong())
            constants["JSON_UNESCAPED_UNICODE"] = PhpInt(PhpBuiltins.JSON_UNESCAPED_UNICODE.toLong())
            constants["PREG_SPLIT_NO_EMPTY"] = PhpInt(PhpBuiltins.PREG_SPLIT_NO_EMPTY.toLong())

            val serverArr = PhpArray().apply {
                set(PhpString("PHP_VERSION"), PhpString("8.2-widgetcraft"))
                set(PhpString("SERVER_SOFTWARE"), PhpString("WidgetCraft"))
                set(PhpString("REQUEST_TIME"), PhpInt(nowSec))
                set(PhpString("REQUEST_TIME_FLOAT"), PhpFloat(System.currentTimeMillis() / 1000.0))
            }
            val widgetArr = PhpArray().apply {
                set(PhpString("title"), PhpString(widgetTitle))
                set(PhpString("size"), PhpString(widgetSize))
                set(PhpString("timestamp"), PhpInt(nowSec))
            }
            val stateArr = PhpArray().apply {
                for ((k, v) in initialState) {
                    set(PhpString(k), PhpString(v))
                }
            }
            globalScope.vars["_SERVER"] = serverArr
            globalScope.vars["_WIDGET"] = widgetArr
            globalScope.vars["_WIDGET_STATE"] = stateArr
            globalScope.vars["_GET"] = PhpArray()
            globalScope.vars["_POST"] = PhpArray()
        }

        fun extractWidgetState(): Map<String, String> {
            val arr = globalScope.vars["_WIDGET_STATE"] as? PhpArray ?: return emptyMap()
            val out = linkedMapOf<String, String>()
            for ((k, v) in arr.entries) {
                if (v !== PhpNull && v !is PhpCallable) {
                    out[k] = v.toPhpString()
                }
            }
            return out
        }

        fun takeOutput(): String {
            val s = output.toString()
            output.setLength(0)
            return s
        }

        override fun setConstant(name: String, value: PhpVal) {
            constants[name] = value
        }

        override fun log(message: String) {
            if (logs.size < 30) logs += message
        }

        override fun appendOutput(text: String) {
            if (output.length + text.length > MAX_OUTPUT_CHARS) {
                throw PhpRuntimeException("Output size limit exceeded")
            }
            output.append(text)
        }

        fun runProgram(stmts: List<PhpStmt>) {
            // Hoist top-level named function declarations
            for (s in stmts) {
                if (s is FunctionDeclStmt) {
                    functions[s.name.lowercase(Locale.US)] = UserFunction(s.params, s.body, emptyMap())
                }
            }
            for (s in stmts) {
                if (s is FunctionDeclStmt) continue
                try {
                    execStmt(s)
                } catch (_: ControlSignal.Return) {
                    break
                }
            }
        }

        private fun step(line: Int) {
            stepCount++
            if (stepCount > MAX_STEPS) {
                throw PhpRuntimeException("Execution limit exceeded ($MAX_STEPS steps)", line)
            }
        }

        private fun currentScope(): Scope = scopes.last()

        private fun readVar(name: String): PhpVal {
            val scope = currentScope()
            if (name in scope.globalsLinked) {
                return globalScope.vars[name] ?: PhpNull
            }
            return scope.vars[name] ?: PhpNull
        }

        private fun writeVar(name: String, value: PhpVal) {
            val scope = currentScope()
            if (name in scope.globalsLinked) {
                globalScope.vars[name] = value
            } else {
                scope.vars[name] = value
            }
        }

        private fun execStmt(stmt: PhpStmt) {
            step(stmt.line)
            when (stmt) {
                is BlockStmt -> {
                    for (inner in stmt.statements) {
                        execStmt(inner)
                    }
                }
                is ExprStmt -> evalExpr(stmt.expr)
                is EchoStmt -> {
                    for (expr in stmt.exprs) {
                        val text = evalExpr(expr).toPhpString()
                        appendOutput(if (stmt.isShortEcho && autoescape) escapeHtml(text) else text)
                    }
                }
                is IfStmt -> {
                    var matched = false
                    for ((cond, body) in stmt.branches) {
                        if (evalExpr(cond).toPhpBool()) {
                            matched = true
                            execStmt(body)
                            break
                        }
                    }
                    if (!matched && stmt.elseBranch != null) {
                        execStmt(stmt.elseBranch)
                    }
                }
                is WhileStmt -> {
                    while (evalExpr(stmt.cond).toPhpBool()) {
                        step(stmt.line)
                        try {
                            execStmt(stmt.body)
                        } catch (b: ControlSignal.Break) {
                            if (b.levels > 1) throw ControlSignal.Break(b.levels - 1)
                            break
                        } catch (c: ControlSignal.Continue) {
                            if (c.levels > 1) throw ControlSignal.Continue(c.levels - 1)
                            continue
                        }
                    }
                }
                is DoWhileStmt -> {
                    do {
                        step(stmt.line)
                        try {
                            execStmt(stmt.body)
                        } catch (b: ControlSignal.Break) {
                            if (b.levels > 1) throw ControlSignal.Break(b.levels - 1)
                            break
                        } catch (c: ControlSignal.Continue) {
                            if (c.levels > 1) throw ControlSignal.Continue(c.levels - 1)
                        }
                    } while (evalExpr(stmt.cond).toPhpBool())
                }
                is ForStmt -> {
                    stmt.init.forEach { evalExpr(it) }
                    while (true) {
                        step(stmt.line)
                        val keepGoing = if (stmt.cond.isEmpty()) true else stmt.cond.map { evalExpr(it) }.last().toPhpBool()
                        if (!keepGoing) break
                        try {
                            execStmt(stmt.body)
                        } catch (b: ControlSignal.Break) {
                            if (b.levels > 1) throw ControlSignal.Break(b.levels - 1)
                            break
                        } catch (c: ControlSignal.Continue) {
                            if (c.levels > 1) throw ControlSignal.Continue(c.levels - 1)
                        }
                        stmt.step.forEach { evalExpr(it) }
                    }
                }
                is ForeachStmt -> {
                    val iter = evalExpr(stmt.iterable)
                    val arr = iter as? PhpArray ?: return
                    val snapshot = arr.entries.entries.toList()
                    for ((k, v) in snapshot) {
                        step(stmt.line)
                        if (stmt.keyVar != null) {
                            val keyVal = k.toLongOrNull()?.let { PhpInt(it) } ?: PhpString(k)
                            writeVar(stmt.keyVar, keyVal)
                        }
                        writeVar(stmt.valueVar, v.copyValue())
                        try {
                            execStmt(stmt.body)
                        } catch (b: ControlSignal.Break) {
                            if (b.levels > 1) throw ControlSignal.Break(b.levels - 1)
                            break
                        } catch (c: ControlSignal.Continue) {
                            if (c.levels > 1) throw ControlSignal.Continue(c.levels - 1)
                            continue
                        }
                    }
                }
                is SwitchStmt -> {
                    val target = evalExpr(stmt.target)
                    var fallThrough = false
                    var matchedIndex = -1
                    for ((idx, c) in stmt.cases.withIndex()) {
                        if (c.match != null && PhpOps.looseEquals(target, evalExpr(c.match))) {
                            matchedIndex = idx
                            break
                        }
                    }
                    if (matchedIndex < 0) {
                        matchedIndex = stmt.cases.indexOfFirst { it.match == null }
                    }
                    if (matchedIndex >= 0) {
                        for (idx in matchedIndex until stmt.cases.size) {
                            val caseItem = stmt.cases[idx]
                            fallThrough = true
                            try {
                                for (s in caseItem.body) execStmt(s)
                            } catch (b: ControlSignal.Break) {
                                if (b.levels > 1) throw ControlSignal.Break(b.levels - 1)
                                break
                            }
                        }
                    }
                    @Suppress("UNUSED_VARIABLE")
                    val ignored = fallThrough
                }
                is BreakStmt -> throw ControlSignal.Break(stmt.levels.coerceAtLeast(1))
                is ContinueStmt -> throw ControlSignal.Continue(stmt.levels.coerceAtLeast(1))
                is ReturnStmt -> throw ControlSignal.Return(stmt.value?.let { evalExpr(it) } ?: PhpNull)
                is GlobalStmt -> {
                    val scope = currentScope()
                    if (scope !== globalScope) {
                        scope.globalsLinked.addAll(stmt.vars)
                    }
                }
                is UnsetStmt -> {
                    for (t in stmt.targets) {
                        when (t) {
                            is VarExpr -> {
                                val scope = currentScope()
                                if (t.name in scope.globalsLinked) globalScope.vars.remove(t.name)
                                else scope.vars.remove(t.name)
                            }
                            is IndexExpr -> {
                                val arr = evalExpr(t.target) as? PhpArray
                                val key = t.index?.let { evalExpr(it) }
                                if (arr != null && key != null) arr.remove(key)
                            }
                            else -> Unit
                        }
                    }
                }
                is ConstDeclStmt -> {
                    constants[stmt.name] = evalExpr(stmt.value)
                }
                is FunctionDeclStmt -> {
                    functions[stmt.name.lowercase(Locale.US)] = UserFunction(stmt.params, stmt.body, emptyMap())
                }
                is ThrowStmt -> {
                    val v = evalExpr(stmt.expr)
                    val obj = if (v is PhpObject) {
                        v
                    } else {
                        PhpObject(
                            className = "Exception",
                            properties = linkedMapOf(
                                "message" to PhpString(v.toPhpString()),
                                "code" to PhpInt(0L),
                                "line" to PhpInt(stmt.line.toLong())
                            )
                        )
                    }
                    throw ControlSignal.Thrown(obj, stmt.line)
                }
                is TryCatchStmt -> {
                    try {
                        execStmt(stmt.tryBlock)
                    } catch (thrown: ControlSignal.Thrown) {
                        val clause = findMatchingCatchClause(stmt.catches, thrown.exception.className)
                        if (clause != null) {
                            if (clause.varName != null) {
                                writeVar(clause.varName, thrown.exception)
                            }
                            execStmt(clause.body)
                        } else {
                            throw thrown
                        }
                    } catch (rt: PhpRuntimeException) {
                        val synthetic = PhpObject(
                            className = "RuntimeException",
                            properties = linkedMapOf(
                                "message" to PhpString(rt.message ?: "PHP runtime error"),
                                "code" to PhpInt(0L),
                                "line" to PhpInt(rt.line.toLong())
                            )
                        )
                        val clause = findMatchingCatchClause(stmt.catches, synthetic.className)
                        if (clause != null) {
                            if (clause.varName != null) {
                                writeVar(clause.varName, synthetic)
                            }
                            execStmt(clause.body)
                        } else {
                            throw rt
                        }
                    } finally {
                        if (stmt.finallyBlock != null) {
                            execStmt(stmt.finallyBlock)
                        }
                    }
                }
            }
        }

        private fun findMatchingCatchClause(catches: List<CatchClause>, className: String): CatchClause? {
            for (clause in catches) {
                for (expected in clause.exceptionTypes) {
                    if (expected.equals("Throwable", ignoreCase = true) ||
                        expected.equals("Exception", ignoreCase = true) ||
                        expected.equals(className, ignoreCase = true) ||
                        (expected.equals("RuntimeException", ignoreCase = true) && className.equals("RuntimeException", ignoreCase = true))
                    ) {
                        return clause
                    }
                }
            }
            return null
        }

        private fun evalExpr(expr: PhpExpr): PhpVal {
            step(expr.line)
            return when (expr) {
                is LitExpr -> expr.value
                is InterpolatedStringExpr -> PhpString(expr.parts.joinToString("") { evalExpr(it).toPhpString() })
                is VarExpr -> readVar(expr.name)
                is ConstExpr -> constants[expr.name] ?: PhpString(expr.name)
                is ArrayLitExpr -> {
                    val arr = PhpArray()
                    for ((kExpr, vExpr) in expr.items) {
                        val k = kExpr?.let { evalExpr(it) }
                        val v = evalExpr(vExpr).copyValue()
                        arr.set(k, v)
                    }
                    arr
                }
                is IndexExpr -> {
                    val target = evalExpr(expr.target)
                    val idx = expr.index?.let { evalExpr(it) } ?: PhpNull
                    when (target) {
                        is PhpArray -> target.get(idx)
                        is PhpString -> {
                            val i = idx.toPhpLong().toInt()
                            if (i in target.value.indices) PhpString(target.value[i].toString()) else PhpString("")
                        }
                        else -> PhpNull
                    }
                }
                is AssignExpr -> evalAssign(expr)
                is UnaryExpr -> {
                    when (expr.op) {
                        PhpTokenType.AT -> runCatching { evalExpr(expr.expr) }.getOrDefault(PhpNull)
                        PhpTokenType.BANG -> PhpBool(!evalExpr(expr.expr).toPhpBool())
                        PhpTokenType.PLUS -> {
                            val v = evalExpr(expr.expr)
                            if (v.isFloatLike()) PhpFloat(v.toPhpDouble()) else PhpInt(v.toPhpLong())
                        }
                        PhpTokenType.MINUS -> {
                            val v = evalExpr(expr.expr)
                            if (v.isFloatLike()) PhpFloat(-v.toPhpDouble()) else PhpInt(-v.toPhpLong())
                        }
                        else -> PhpNull
                    }
                }
                is IncDecExpr -> evalIncDec(expr)
                is CastExpr -> {
                    val v = evalExpr(expr.expr)
                    when (expr.targetType) {
                        "int", "integer" -> PhpInt(v.toPhpLong())
                        "float", "double", "real" -> PhpFloat(v.toPhpDouble())
                        "string" -> PhpString(v.toPhpString())
                        "bool", "boolean" -> PhpBool(v.toPhpBool())
                        "array" -> if (v is PhpArray) v.copyValue() else if (v === PhpNull) PhpArray() else PhpArray.ofList(listOf(v.copyValue()))
                        else -> v
                    }
                }
                is BinaryExpr -> evalBinary(expr)
                is TernaryExpr -> {
                    val condVal = evalExpr(expr.cond)
                    if (expr.whenTrue == null) {
                        if (condVal.toPhpBool()) condVal else evalExpr(expr.whenFalse)
                    } else {
                        if (condVal.toPhpBool()) evalExpr(expr.whenTrue) else evalExpr(expr.whenFalse)
                    }
                }
                is IssetExpr -> PhpBool(expr.args.all { arg -> isTargetSet(arg) })
                is EmptyExpr -> {
                    val v = when (val t = expr.target) {
                        is VarExpr -> readVar(t.name)
                        is IndexExpr -> evalIndexReadSafe(t)
                        else -> evalExpr(t)
                    }
                    PhpBool(!v.toPhpBool())
                }
                is ClosureExpr -> {
                    val captured = linkedMapOf<String, PhpVal>()
                    if (expr.autoCaptureParentScope) {
                        for ((k, v) in scopes.last().vars) {
                            captured[k] = v.copyValue()
                        }
                    }
                    for (name in expr.useVars) {
                        captured[name] = readVar(name).copyValue()
                    }
                    val fn = UserFunction(expr.params, expr.body, captured)
                    PhpCallable { callArgs -> callUserFunction(fn, callArgs, expr.line) }
                }
                is CallExpr -> evalCall(expr)
                is MatchExpr -> {
                    val subject = evalExpr(expr.target)
                    var defaultBody: PhpExpr? = null
                    var matchedResult: PhpVal? = null
                    var hasMatch = false
                    for (arm in expr.arms) {
                        if (arm.conditions == null) {
                            if (defaultBody == null) defaultBody = arm.body
                            continue
                        }
                        for (cond in arm.conditions) {
                            val condVal = evalExpr(cond)
                            if (PhpOps.strictEquals(subject, condVal)) {
                                matchedResult = evalExpr(arm.body)
                                hasMatch = true
                                break
                            }
                        }
                        if (hasMatch) break
                    }
                    when {
                        hasMatch -> matchedResult ?: PhpNull
                        defaultBody != null -> evalExpr(defaultBody)
                        else -> throw PhpRuntimeException("Unhandled match value '${subject.toPhpString()}'", expr.line)
                    }
                }
                is IncludeExpr -> {
                    val targetPath = evalExpr(expr.pathExpr).toPhpString()
                    log("[sandbox] ${expr.kind}('$targetPath') отключён в изолированной среде виджета")
                    PhpBool(false)
                }
                is NewExpr -> {
                    val args = expr.args.map { evalExpr(it) }
                    val props = linkedMapOf<String, PhpVal>()
                    if (expr.className.endsWith("Exception", ignoreCase = true) ||
                        expr.className.equals("Error", ignoreCase = true)
                    ) {
                        props["message"] = PhpString(args.getOrNull(0)?.toPhpString().orEmpty())
                        props["code"] = PhpInt(args.getOrNull(1)?.toPhpLong() ?: 0L)
                        props["line"] = PhpInt(expr.line.toLong())
                    }
                    PhpObject(expr.className, props)
                }
                is PropertyAccessExpr -> {
                    val target = evalExpr(expr.target)
                    if (target is PhpObject) target.properties[expr.propertyName] ?: PhpNull else PhpNull
                }
                is MethodCallExpr -> {
                    val target = evalExpr(expr.target)
                    val args = expr.args.map { evalExpr(it) }
                    evalMethodCall(target, expr.methodName, args, expr.line)
                }
            }
        }

        private fun evalMethodCall(target: PhpVal, methodName: String, args: List<PhpVal>, line: Int): PhpVal {
            if (target !is PhpObject) {
                throw PhpRuntimeException("Call to member function $methodName() on non-object", line)
            }
            return when (methodName.lowercase(Locale.US)) {
                "getmessage" -> target.properties["message"] ?: PhpString("")
                "getcode" -> target.properties["code"] ?: PhpInt(0L)
                "getline" -> target.properties["line"] ?: PhpInt(line.toLong())
                "__tostring" -> PhpString(target.toPhpString())
                else -> {
                    val propCallable = target.properties[methodName]
                    if (propCallable is PhpCallable) {
                        propCallable.invoker(args)
                    } else {
                        throw PhpRuntimeException("Call to undefined method ${target.className}::$methodName()", line)
                    }
                }
            }
        }

        private fun isTargetSet(arg: PhpExpr): Boolean = when (arg) {
            is VarExpr -> readVar(arg.name) !== PhpNull
            is IndexExpr -> evalIndexReadSafe(arg) !== PhpNull
            else -> evalExpr(arg) !== PhpNull
        }

        private fun evalIndexReadSafe(expr: IndexExpr): PhpVal {
            val container = when (val t = expr.target) {
                is VarExpr -> readVar(t.name)
                is IndexExpr -> evalIndexReadSafe(t)
                else -> evalExpr(t)
            }
            val arr = container as? PhpArray ?: return PhpNull
            val key = expr.index?.let { evalExpr(it) } ?: return PhpNull
            return arr.get(key)
        }

        private fun evalAssign(expr: AssignExpr): PhpVal {
            if (expr.op == PhpTokenType.COALESCE_ASSIGN) {
                val existing = when (expr.target) {
                    is VarExpr -> readVar(expr.target.name)
                    is IndexExpr -> evalIndexReadSafe(expr.target)
                    else -> PhpNull
                }
                if (existing !== PhpNull) return existing
            }

            val rhs = evalExpr(expr.value).copyValue()
            return assignTarget(expr.target, expr.op, rhs, expr.line)
        }

        private fun assignTarget(target: PhpExpr, op: PhpTokenType, rhs: PhpVal, line: Int): PhpVal {
            when (target) {
                is VarExpr -> {
                    val newVal = if (op == PhpTokenType.ASSIGN || op == PhpTokenType.COALESCE_ASSIGN) {
                        rhs
                    } else {
                        applyCompoundOp(readVar(target.name), op, rhs, line)
                    }
                    writeVar(target.name, newVal)
                    return newVal
                }
                is IndexExpr -> {
                    val arr = ensureMutableArray(target.target, line)
                    val key = target.index?.let { evalExpr(it) }
                    val newVal = if (op == PhpTokenType.ASSIGN || op == PhpTokenType.COALESCE_ASSIGN) {
                        rhs
                    } else {
                        val cur = if (key != null) arr.get(key) else PhpNull
                        applyCompoundOp(cur, op, rhs, line)
                    }
                    arr.set(key, newVal)
                    return newVal
                }
                is PropertyAccessExpr -> {
                    val obj = evalExpr(target.target) as? PhpObject
                        ?: throw PhpRuntimeException("Cannot assign property on non-object", line)
                    val newVal = if (op == PhpTokenType.ASSIGN || op == PhpTokenType.COALESCE_ASSIGN) {
                        rhs
                    } else {
                        applyCompoundOp(obj.properties[target.propertyName] ?: PhpNull, op, rhs, line)
                    }
                    obj.properties[target.propertyName] = newVal
                    return newVal
                }
                else -> throw PhpRuntimeException("Invalid assignment target", line)
            }
        }

        private fun ensureMutableArray(expr: PhpExpr, line: Int): PhpArray {
            when (expr) {
                is VarExpr -> {
                    val cur = readVar(expr.name)
                    if (cur is PhpArray) return cur
                    val created = PhpArray()
                    writeVar(expr.name, created)
                    return created
                }
                is IndexExpr -> {
                    val parent = ensureMutableArray(expr.target, line)
                    val key = expr.index?.let { evalExpr(it) }
                    val existing = if (key != null) parent.get(key) else PhpNull
                    if (existing is PhpArray) return existing
                    val created = PhpArray()
                    parent.set(key, created)
                    return created
                }
                else -> throw PhpRuntimeException("Target is not an array", line)
            }
        }

        private fun applyCompoundOp(cur: PhpVal, op: PhpTokenType, rhs: PhpVal, line: Int): PhpVal = when (op) {
            PhpTokenType.PLUS_ASSIGN -> PhpOps.add(cur, rhs)
            PhpTokenType.MINUS_ASSIGN -> PhpOps.sub(cur, rhs)
            PhpTokenType.STAR_ASSIGN -> PhpOps.mul(cur, rhs)
            PhpTokenType.SLASH_ASSIGN -> PhpOps.div(cur, rhs, line)
            PhpTokenType.PERCENT_ASSIGN -> PhpOps.mod(cur, rhs, line)
            PhpTokenType.DOT_ASSIGN -> PhpString(cur.toPhpString() + rhs.toPhpString())
            else -> rhs
        }

        private fun evalIncDec(expr: IncDecExpr): PhpVal {
            val cur = when (expr.target) {
                is VarExpr -> readVar(expr.target.name)
                is IndexExpr -> evalIndexReadSafe(expr.target)
                else -> throw PhpRuntimeException("Invalid increment/decrement target", expr.line)
            }
            val delta = if (expr.increment) PhpInt(1) else PhpInt(-1)
            val next = if (cur === PhpNull && expr.increment) PhpInt(1) else PhpOps.add(cur, delta)
            assignTarget(expr.target, PhpTokenType.ASSIGN, next, expr.line)
            return if (expr.prefix) next else cur
        }

        private fun evalBinary(expr: BinaryExpr): PhpVal {
            return when (expr.op) {
                PhpTokenType.AND -> {
                    if (!evalExpr(expr.left).toPhpBool()) PhpBool(false) else PhpBool(evalExpr(expr.right).toPhpBool())
                }
                PhpTokenType.OR -> {
                    if (evalExpr(expr.left).toPhpBool()) PhpBool(true) else PhpBool(evalExpr(expr.right).toPhpBool())
                }
                PhpTokenType.COALESCE -> {
                    val l = when (val t = expr.left) {
                        is VarExpr -> readVar(t.name)
                        is IndexExpr -> evalIndexReadSafe(t)
                        else -> evalExpr(t)
                    }
                    if (l !== PhpNull) l else evalExpr(expr.right)
                }
                else -> {
                    val l = evalExpr(expr.left)
                    val r = evalExpr(expr.right)
                    when (expr.op) {
                        PhpTokenType.PLUS -> PhpOps.add(l, r)
                        PhpTokenType.MINUS -> PhpOps.sub(l, r)
                        PhpTokenType.STAR -> PhpOps.mul(l, r)
                        PhpTokenType.SLASH -> PhpOps.div(l, r, expr.line)
                        PhpTokenType.PERCENT -> PhpOps.mod(l, r, expr.line)
                        PhpTokenType.POWER -> PhpOps.pow(l, r)
                        PhpTokenType.DOT -> PhpString(l.toPhpString() + r.toPhpString())
                        PhpTokenType.EQ -> PhpBool(PhpOps.looseEquals(l, r))
                        PhpTokenType.NEQ -> PhpBool(!PhpOps.looseEquals(l, r))
                        PhpTokenType.IDENTICAL -> PhpBool(PhpOps.strictEquals(l, r))
                        PhpTokenType.NOT_IDENTICAL -> PhpBool(!PhpOps.strictEquals(l, r))
                        PhpTokenType.LT -> PhpBool(PhpOps.compare(l, r) < 0)
                        PhpTokenType.LTE -> PhpBool(PhpOps.compare(l, r) <= 0)
                        PhpTokenType.GT -> PhpBool(PhpOps.compare(l, r) > 0)
                        PhpTokenType.GTE -> PhpBool(PhpOps.compare(l, r) >= 0)
                        PhpTokenType.SPACESHIP -> PhpInt(PhpOps.compare(l, r).toLong())
                        else -> PhpNull
                    }
                }
            }
        }

        private fun evalCall(expr: CallExpr): PhpVal {
            val calleeName = when (val c = expr.callee) {
                is ConstExpr -> c.name
                else -> null
            }

            if (calleeName != null) {
                val lower = calleeName.lowercase(Locale.US)
                if (PhpBuiltins.isTimeOrRandomFunction(lower)) {
                    usesDynamicClockOrRandom = true
                }
                // Mutating array functions passed by lvalue
                if (lower in setOf("sort", "rsort", "asort", "arsort", "ksort", "krsort", "array_push", "array_pop", "array_shift", "array_unshift")) {
                    return evalMutatingArrayBuiltin(lower, expr.args, expr.line)
                }
                val args = expr.args.map { evalExpr(it) }
                PhpBuiltins.invoke(lower, args, this, expr.line)?.let { return it }
                functions[lower]?.let { return callUserFunction(it, args, expr.line) }
                throw PhpRuntimeException("Call to undefined function $calleeName()", expr.line)
            }

            val fnVal = evalExpr(expr.callee)
            val args = expr.args.map { evalExpr(it) }
            return invokeCallable(fnVal, args, expr.line)
        }

        private fun evalMutatingArrayBuiltin(name: String, argExprs: List<PhpExpr>, line: Int): PhpVal {
            val firstExpr = argExprs.firstOrNull() ?: return PhpBool(false)
            val arr = when (firstExpr) {
                is VarExpr -> readVar(firstExpr.name) as? PhpArray
                is IndexExpr -> evalIndexReadSafe(firstExpr) as? PhpArray
                else -> evalExpr(firstExpr) as? PhpArray
            } ?: return PhpBool(false)

            when (name) {
                "sort", "rsort" -> {
                    val vals = arr.entries.values.toMutableList()
                    vals.sortWith { a, b -> if (name == "sort") PhpOps.compare(a, b) else PhpOps.compare(b, a) }
                    arr.entries.clear()
                    arr.nextIntKey = 0L
                    vals.forEach { arr.set(null, it) }
                    return PhpBool(true)
                }
                "asort", "arsort" -> {
                    val pairs = arr.entries.entries.map { it.key to it.value }.sortedWith { a, b ->
                        if (name == "asort") PhpOps.compare(a.second, b.second) else PhpOps.compare(b.second, a.second)
                    }
                    arr.entries.clear()
                    pairs.forEach { arr.entries[it.first] = it.second }
                    return PhpBool(true)
                }
                "ksort", "krsort" -> {
                    val pairs = arr.entries.entries.map { it.key to it.value }.sortedWith { a, b ->
                        if (name == "ksort") a.first.compareTo(b.first) else b.first.compareTo(a.first)
                    }
                    arr.entries.clear()
                    pairs.forEach { arr.entries[it.first] = it.second }
                    return PhpBool(true)
                }
                "array_push" -> {
                    for (i in 1 until argExprs.size) {
                        arr.set(null, evalExpr(argExprs[i]).copyValue())
                    }
                    return PhpInt(arr.entries.size.toLong())
                }
                "array_pop" -> {
                    val lastKey = arr.entries.keys.lastOrNull() ?: return PhpNull
                    return arr.entries.remove(lastKey) ?: PhpNull
                }
                "array_shift" -> {
                    val firstKey = arr.entries.keys.firstOrNull() ?: return PhpNull
                    val removed = arr.entries.remove(firstKey) ?: PhpNull
                    val reindexed = PhpArray()
                    for ((k, v) in arr.entries) {
                        if (k.toLongOrNull() != null) reindexed.set(null, v) else reindexed.entries[k] = v
                    }
                    arr.entries.clear()
                    arr.entries.putAll(reindexed.entries)
                    arr.nextIntKey = reindexed.nextIntKey
                    return removed
                }
                "array_unshift" -> {
                    val prepended = argExprs.drop(1).map { evalExpr(it).copyValue() }
                    val newArr = PhpArray()
                    prepended.forEach { newArr.set(null, it) }
                    for ((k, v) in arr.entries) {
                        if (k.toLongOrNull() != null) newArr.set(null, v) else newArr.entries[k] = v
                    }
                    arr.entries.clear()
                    arr.entries.putAll(newArr.entries)
                    arr.nextIntKey = newArr.nextIntKey
                    return PhpInt(arr.entries.size.toLong())
                }
            }
            return PhpBool(false)
        }

        override fun invokeCallable(callable: PhpVal, args: List<PhpVal>, line: Int): PhpVal {
            if (callable is PhpCallable) return callable.invoker(args)
            if (callable is PhpString) {
                val fnName = callable.value.lowercase(Locale.US)
                PhpBuiltins.invoke(fnName, args, this, line)?.let { return it }
                functions[fnName]?.let { return callUserFunction(it, args, line) }
            }
            throw PhpRuntimeException("Value is not callable", line)
        }

        private fun callUserFunction(fn: UserFunction, args: List<PhpVal>, line: Int): PhpVal {
            if (callDepth >= MAX_CALL_DEPTH) {
                throw PhpRuntimeException("Maximum call stack depth ($MAX_CALL_DEPTH) exceeded", line)
            }
            val scope = Scope()
            for ((k, v) in fn.capturedVars) {
                scope.vars[k] = v.copyValue()
            }
            for ((idx, param) in fn.params.withIndex()) {
                val argVal = if (idx < args.size) {
                    args[idx].copyValue()
                } else {
                    param.defaultExpr?.let { evalExpr(it) } ?: PhpNull
                }
                scope.vars[param.name] = argVal
            }
            scopes.addLast(scope)
            callDepth++
            return try {
                execStmt(fn.body)
                PhpNull
            } catch (ret: ControlSignal.Return) {
                ret.value
            } finally {
                callDepth--
                scopes.removeLast()
            }
        }
    }
}
