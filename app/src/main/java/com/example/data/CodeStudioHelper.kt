package com.example.data

/**
 * Pure Kotlin local static security & quality scanner for pasted code/config snippets.
 * Runs fully on-device with zero network calls and never logs secret contents.
 */
object CodeStudioHelper {
    private val RULES: List<Triple<Regex, FindingSeverity, Pair<String, String>>> = listOf(
        Triple(
            Regex("""AIza[0-9A-Za-z_\-]{20,}"""),
            FindingSeverity.HIGH,
            "مفتاح Google/Firebase مضمّن" to "لا تضع مفتاح API داخل الكود؛ استخدم BuildConfig/Secrets أو خادماً خلفياً.",
        ),
        Triple(
            Regex("""(?:sk-[A-Za-z0-9]{16,}|ghp_[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9\-]{10,})"""),
            FindingSeverity.HIGH,
            "رمز سري مضمّن" to "يبدو أن السطر يحتوي على Token أو مفتاح خاص؛ انقله فوراً إلى مدير الأسرار.",
        ),
        Triple(
            Regex("""(?i)(password|passwd|client_secret|api_secret|private_key)\s*[:=]\s*["'][^"']{4,}["']"""),
            FindingSeverity.HIGH,
            "كلمة مرور أو سر ثابت" to "إزالة بيانات الدخول الثابتة واستبدالها بمتغير بيئة آمن أو OAuth.",
        ),
        Triple(
            Regex("""(?i)http://(?!localhost|127\.0\.0\.1)[^\s"']+"""),
            FindingSeverity.MEDIUM,
            "رابط غير مشفّر (HTTP)" to "استخدم HTTPS لمنع اعتراض البيانات أثناء النقل.",
        ),
        Triple(
            Regex("""(?i)(READ_EXTERNAL_STORAGE|READ_MEDIA_IMAGES|READ_MEDIA_VIDEO)"""),
            FindingSeverity.MEDIUM,
            "إذن تخزين واسع" to "للتوافق مع سياسات Google Play استخدم Photo Picker أو SAF بدلاً من الأذونات الواسعة.",
        ),
        Triple(
            Regex("""(?i)(SELECT|INSERT|UPDATE|DELETE)\s+.+\$\{"""),
            FindingSeverity.HIGH,
            "احتمال حقن SQL" to "استخدم الاستعلامات المُعلمة (Parameterized Queries) بدلاً من دمج النصوص.",
        ),
        Triple(
            Regex("""(?i)Log\.(d|i|v)\([^)]*(token|secret|password|bearer)"""),
            FindingSeverity.MEDIUM,
            "احتمال تسريب رمز في السجلات" to "لا تطبع الرموز أو كلمات المرور داخل Logcat.",
        ),
        Triple(
            Regex("""!!"""),
            FindingSeverity.LOW,
            "عامل فرض غير صفري (!!) في Kotlin" to "يفضّل استخدام safe call أو checkNotNull مع رسالة واضحة لتفادي NullPointerException.",
        ),
    )

    fun scanSnippet(code: String): List<CodeSecurityFinding> {
        if (code.isBlank()) return emptyList()
        val findings = mutableListOf<CodeSecurityFinding>()
        code.lines().forEachIndexed { index, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            RULES.forEach { (regex, severity, msg) ->
                if (regex.containsMatchIn(trimmed)) {
                    findings.add(
                        CodeSecurityFinding(
                            severity = severity,
                            ruleTitleAr = msg.first,
                            detailAr = msg.second,
                            lineNumber = index + 1,
                        )
                    )
                }
            }
        }
        return findings
    }

    fun summarizeFindingsAr(findings: List<CodeSecurityFinding>): String {
        if (findings.isEmpty()) return "لم يرصد الفحص المحلي السريع ملاحظات أمنية أو أذونات حساسة."
        val high = findings.count { it.severity == FindingSeverity.HIGH }
        val med = findings.count { it.severity == FindingSeverity.MEDIUM }
        val low = findings.count { it.severity == FindingSeverity.LOW }
        return "رُصدت ${findings.size} ملاحظة (عالي: $high • متوسط: $med • منخفض: $low)."
    }
}
