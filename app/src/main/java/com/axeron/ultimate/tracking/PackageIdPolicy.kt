package com.axeron.ultimate.tracking

/** Pure validation for an explicitly user-entered Android package identifier. */
object PackageIdPolicy {
    private val pattern = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    fun isValid(value: String): Boolean = pattern.matches(value.trim())
}
