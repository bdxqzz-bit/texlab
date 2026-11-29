package com.bdx.texlab.data

import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A file attached to a method, addressed through the proxy (`url` is a proxy-relative path). */
@Serializable
data class PdfAttachment(
    val id: String = "",
    val url: String = "",
    val filename: String? = null,
    val size: Long? = null,
    val type: String? = null,
)

/** One textile test method, as published by the proxy server. */
data class TestMethod(
    /** The method designation, e.g. `ISO 1833-17` (Airtable column `Method`). */
    val id: String,
    val title: String,
    val code: String,
    /** Full title, e.g. "Textiles — Quantitative chemical analysis …" (`Method Name`). */
    val name: String = "",
    /** Edition/year, e.g. `2019` (`Version`). */
    val year: String = "",
    val category: String,
    val summary: String,
    val standard: String,
    val pdf: PdfAttachment?,
) {
    /** Second line on a card: full name, or the scope when the name is missing. */
    val subtitle: String
        get() = name.takeIf { it.isNotBlank() } ?: summary
    val hasPdf: Boolean get() = pdf != null

    val fileName: String
        get() {
            val attached = pdf?.filename?.takeIf { it.isNotBlank() }
            return sanitizeFileName(attached ?: "$title.pdf")
        }

    val sizeLabel: String?
        get() = pdf?.size?.takeIf { it > 0 }?.let { bytes ->
            when {
                bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / (1024f * 1024f))
                else -> "%d KB".format((bytes / 1024).coerceAtLeast(1))
            }
        }
}

/** Membership levels, lowest first. Every new Google account joins at [BASIC]. */
enum class MembershipLevel(val label: String) {
    BASIC("Basic"),
    PRO("Pro"),
    MAX("Max"),
    ;

    companion object {
        /** Unknown or missing values read as Basic, never as a higher level. */
        fun from(raw: String?): MembershipLevel = when (raw?.trim()?.lowercase()) {
            "pro" -> PRO
            "max" -> MAX
            else -> BASIC
        }
    }
}

/**
 * Today's allowance for the signed-in member. The proxy enforces these numbers and returns the
 * counters with every PDF response, so this is only what the UI shows.
 */
data class UsageQuota(
    val level: MembershipLevel,
    val viewsLimit: Int,
    val viewsUsed: Int,
    val downloadsLimit: Int,
    val downloadsUsed: Int,
    /** Daily "Ask AI" questions, shown in the document assistant. */
    val asksLimit: Int = 0,
    val asksUsed: Int = 0,
) {
    val viewsLeft: Int get() = (viewsLimit - viewsUsed).coerceAtLeast(0)
    val downloadsLeft: Int get() = (downloadsLimit - downloadsUsed).coerceAtLeast(0)
    val asksLeft: Int get() = (asksLimit - asksUsed).coerceAtLeast(0)
    val canView: Boolean get() = viewsLeft > 0
    val canDownload: Boolean get() = downloadsLeft > 0
    val canAsk: Boolean get() = asksLeft > 0
}

/** How one method-test question is answered. */
enum class QuizQuestionType { CHOICE, SHORT }

/**
 * One question of a method test. A [QuizQuestionType.CHOICE] question carries [options] and the
 * index of the right one; a [QuizQuestionType.SHORT] question carries the expected [answer] and the
 * other forms in [accept] that also count. The Worker writes the test and sends the key with it,
 * so grading needs no second AI call.
 */
data class MethodQuizQuestion(
    val id: Int,
    val type: QuizQuestionType,
    val prompt: String,
    val options: List<String> = emptyList(),
    val answerIndex: Int = -1,
    val answer: String = "",
    val accept: List<String> = emptyList(),
    val explanation: String = "",
) {
    val isChoice: Boolean get() = type == QuizQuestionType.CHOICE

    /** The right option's text, for the answer line after grading. */
    val correctAnswer: String
        get() = if (isChoice) options.getOrElse(answerIndex) { "" } else answer

    /** True when [response] is the chosen option's index or an accepted short answer. */
    fun accepts(response: String): Boolean {
        if (isChoice) return response.trim().toIntOrNull() == answerIndex
        val given = quizWords(response)
        if (given.isEmpty()) return false
        return (accept + answer)
            .map(::quizWords)
            .filter { it.isNotEmpty() }
            .any { expected -> quizWordsMatch(given, expected) }
    }
}

/** A five-question test about one method, plus the Ask AI counters it charged. */
data class MethodQuiz(
    val methodId: String,
    val questions: List<MethodQuizQuestion> = emptyList(),
    val asksLimit: Int = 0,
    val asksUsed: Int = 0,
)

/** Words that never change an answer's meaning, so "the cellulose" still answers "cellulose". */
private val QUIZ_FILLER_WORDS = setOf(
    "a", "an", "the", "of", "in", "on", "is", "are", "it", "its", "and", "or", "to",
    "that", "this", "be", "as",
)

/** Words that turn an answer into its opposite, so an answer carrying one is never accepted. */
private val QUIZ_NEGATIONS = setOf(
    "not", "no", "never", "none", "nor", "neither", "cannot", "cant", "dont", "doesnt",
    "isnt", "except", "without", "non", "incorrect", "wrong", "false",
)

/** The words of an answer: lower case, punctuation split, filler dropped, plurals folded. */
private fun quizWords(raw: String): List<String> =
    raw.lowercase(Locale.US)
        .split(Regex("[^a-z0-9]+"))
        .filter { it.isNotEmpty() && it !in QUIZ_FILLER_WORDS }
        .map(::quizSingular)

private fun quizSingular(word: String): String =
    if (word.length > 3 && word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us")) {
        word.dropLast(1)
    } else {
        word
    }

/**
 * True when [given] says what [expected] says. A couple of extra words still count ("cotton
 * fibres" answers "cotton"), but no word that negates it: "not cellulose" is not "cellulose".
 */
private fun quizWordsMatch(given: List<String>, expected: List<String>): Boolean {
    val givenSet = given.toSet()
    val expectedSet = expected.toSet()
    if (givenSet == expectedSet) return true
    // Spacing variants: "sulphuric acid" and "sulphuricacid".
    if (given.joinToString("") == expected.joinToString("")) return true
    val extra = (givenSet - expectedSet) + (expectedSet - givenSet)
    val oneCoversTheOther = givenSet.containsAll(expectedSet) || expectedSet.containsAll(givenSet)
    return oneCoversTheOther && extra.size <= 2 && extra.none { it in QUIZ_NEGATIONS }
}

/** Result of asking the proxy for the signed-in Google account's membership. */
sealed interface MembershipResult {
    data class Approved(
        val name: String,
        val role: String,
        val level: MembershipLevel = MembershipLevel.BASIC,
        val firstName: String = "",
        val lastName: String = "",
        val photoUrl: String? = null,
        val quota: UsageQuota? = null,
        /** ISO time the invite-earned Pro trial ends, when one is running. */
        val proUntil: String? = null,
        /** The proxy had no Members row for this Google account before this request: a new sign-up. */
        val newAccount: Boolean = false,
        /** Days of Pro an invitation code earns, as the proxy configures it. */
        val trialDays: Int = 0,
    ) : MembershipResult

    data object NotAMember : MembershipResult
    data class Failed(val message: String) : MembershipResult
}

/**
 * How long a Pro membership still runs. The proxy ends a trial or an upload-earned stretch of Pro
 * at an exact instant; this turns it into the date to show and the whole days left.
 */
data class ProTimeLeft(val untilLabel: String, val daysLeft: Int) {
    /** "6 days left" / "1 day left" / "Ends today" — never negative. */
    val remainingLabel: String
        get() = when {
            daysLeft <= 0 -> "Ends today"
            daysLeft == 1 -> "1 day left"
            else -> "$daysLeft days left"
        }
}

/** Reads the ISO end of a Pro stretch; null when there is no end date on the row. */
fun proTimeLeft(iso: String?): ProTimeLeft? {
    val at = iso?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { runCatching { Instant.parse(it) }.getOrNull() }
        ?: return null
    val hours = Duration.between(Instant.now(), at).toHours()
    val days = kotlin.math.ceil(hours / 24.0).toInt().coerceAtLeast(0)
    val untilLabel = dateLabel(at.toString()) ?: return null
    return ProTimeLeft(untilLabel, days)
}

/** "3 Dec 2026" for an ISO timestamp, read in the device's zone; null for a missing value. */
internal fun dateLabel(iso: String?): String? = iso?.let {
    runCatching { Instant.parse(it) }.getOrNull()?.let { at ->
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(at)
    }
}

/**
 * The signed-in member's invitation code and the Pro trial it earns. The proxy creates the code on
 * the first request and never changes it; [proUntil] is the end of a running trial, earned when
 * this member redeemed someone else's code or someone redeemed theirs.
 */
data class InviteInfo(
    val code: String = "",
    val proUntil: String? = null,
    val trialDays: Int = 7,
    val invites: Int = 0,
    val redeemed: Boolean = false,
) {
    /** "3 Dec 2026" for the day the trial ends, or null when no trial is running. */
    val proUntilLabel: String? get() = dateLabel(proUntil)
}

/**
 * What the proxy answered after a member submitted a method/document for review. Approval adds
 * between 1 and 30 days of Pro; the reply is only the review status and the line to show.
 */
data class MethodUploadResult(
    val status: String = "Pending",
    val note: String = "",
)

/** Roles in the Members table that may use the admin console. Mirrors the Worker's ADMIN_ROLES. */
private val ADMIN_ROLES = setOf("admin", "administrator", "owner", "manager")

fun isAdminRole(role: String?): Boolean {
    val clean = role?.trim()?.lowercase() ?: return false
    return clean in ADMIN_ROLES
}

/**
 * Roles an administrator may assign from the console. Mirrors the Worker's assignable roles;
 * an unknown stored role reads as [MEMBER], which is the least privileged.
 */
enum class AdminRole(val label: String) {
    MEMBER("Member"),
    MANAGER("Manager"),
    ADMIN("Admin"),
    OWNER("Owner"),
    ;

    companion object {
        fun from(raw: String?): AdminRole =
            entries.firstOrNull { it.label.equals(raw?.trim(), ignoreCase = true) } ?: MEMBER
    }
}

/** Membership statuses the console may assign. A row without a status is active. */
enum class MemberStatus(val label: String) {
    ACTIVE("Active"),
    PENDING("Pending"),
    DISABLED("Disabled"),
    ;

    companion object {
        fun from(raw: String?): MemberStatus = when (raw?.trim()?.lowercase()) {
            null, "", "active", "approved", "member", "yes", "true", "1", "paid", "current", "enabled" -> ACTIVE
            "pending" -> PENDING
            else -> DISABLED
        }
    }
}

/** One row in the admin console's member list, and the member detail view. */
data class AdminMember(
    val id: String,
    val email: String,
    val name: String,
    val levelLabel: String,
    val role: String,
    /** The member has turned notifications on and registered a device. */
    val device: Boolean,
    val firstName: String = "",
    val lastName: String = "",
    /** The raw Members Status column (`Active`, `Pending`, `Revoked`, …); blank means active. */
    val status: String = "",
    val photoUrl: String? = null,
    /** The day this device last registered, when the row records it. */
    val registeredAt: String = "",
    /** ISO time of this member's last request to the proxy, when the row records it. */
    val lastActiveAt: String = "",
    /** True while that request is recent enough to earn the console's green dot. */
    val online: Boolean = false,
    val viewsUsed: Int = 0,
    val viewsLimit: Int = 0,
    val downloadsUsed: Int = 0,
    val downloadsLimit: Int = 0,
    /** ISO end of this member's Pro stretch, when the proxy reports one. */
    val proUntil: String = "",
) {
    val isAdmin: Boolean get() = isAdminRole(role)
    val displayName: String get() = name.takeIf { it.isNotBlank() } ?: email.substringBefore('@')
    val level: MembershipLevel get() = MembershipLevel.from(levelLabel)
    val adminRole: AdminRole get() = AdminRole.from(role)
    val memberStatus: MemberStatus get() = MemberStatus.from(status)
    /** False only when the Status column names something that does not grant access. */
    val active: Boolean get() = memberStatus == MemberStatus.ACTIVE
    val statusLabel: String get() = status.takeIf { it.isNotBlank() } ?: MemberStatus.ACTIVE.label
    /**
     * The console's presence line: "Active now" for the member using the app right now, otherwise
     * how long ago they were last seen. Null for a member who never has been, so their row is not
     * padded with a line that says nothing.
     */
    val lastSeenLabel: String?
        get() = when {
            online -> "Active now"
            lastActiveAt.isBlank() -> null
            else -> "Last active ${relativeTime(lastActiveAt)}"
        }

    /**
     * For a Pro member only: when that Pro ends and how long is left. Basic and Max have no
     * time-limited membership, so they get no line at all.
     */
    val proUntilSummary: String?
        get() {
            if (level != MembershipLevel.PRO) return null
            val left = proTimeLeft(proUntil) ?: return "No end date"
            return "${left.untilLabel} \u00b7 ${left.remainingLabel}"
        }
}

/** "2 min ago" / "3 h ago" / "on 21 Nov" for an ISO timestamp, read in the device's zone. */
private fun relativeTime(iso: String): String {
    val at = runCatching { Instant.parse(iso) }.getOrNull() ?: return "recently"
    val minutes = Duration.between(at, Instant.now()).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 60 * 24 -> "${minutes / 60} h ago"
        minutes < 60 * 24 * 7 -> "${minutes / (60 * 24)} d ago"
        else -> "on " + DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(at)
    }
}

/** One report or request a member sent from inside the app; the admin console lists these. */
data class MemberMessage(
    val id: String,
    val email: String,
    val name: String,
    val kind: String,
    val subject: String,
    val message: String,
    val appVersion: String = "",
    val device: String = "",
    val status: String = "",
    /** ISO timestamp from the Messages row, e.g. `2026-11-24T09:15:00.000Z`. */
    val createdAt: String = "",
) {
    val isRequest: Boolean get() = kind.equals("Request", ignoreCase = true)
    val kindLabel: String get() = kind.trim().ifBlank { "Report" }
    val displayName: String get() = name.takeIf { it.isNotBlank() } ?: email.substringBefore('@')
    val headline: String get() = subject.takeIf { it.isNotBlank() } ?: kindLabel
    val dateLabel: String get() = createdAt.take(10)
}

/**
 * One method or document a member submitted for review, as the admin console lists it. The AI
 * columns ([methodName], [scope], [standard]) are filled by the console's "Analyse with AI"
 * action and stored on the Airtable row.
 */
data class MethodUpload(
    val id: String,
    val title: String,
    val email: String,
    val name: String,
    val status: String,
    val submittedAt: String = "",
    val days: Int = 0,
    val fileName: String = "",
    val contentType: String = "",
    val size: Long = 0,
    val methodName: String = "",
    val scope: String = "",
    val standard: String = "",
    /** `<table>/<recordId>` once the upload was copied into the method library. */
    val publishedIn: String = "",
    val reviewNote: String = "",
) {
    val displayName: String get() = name.takeIf { it.isNotBlank() } ?: email.substringBefore('@')
    val statusLabel: String get() = status.trim().ifBlank { "Pending" }
    val pending: Boolean
        get() = statusLabel.equals("Pending", true) || statusLabel.equals("Upload failed", true)
    val rewarded: Boolean get() = statusLabel.equals("Rewarded", true)
    val rejected: Boolean get() = statusLabel.equals("Rejected", true)
    /** What the console shows as the method's heading: the AI name, else the submitted title. */
    val headline: String
        get() = methodName.takeIf { it.isNotBlank() }
            ?: title.takeIf { it.isNotBlank() }
            ?: fileName.ifBlank { "Untitled upload" }
    val dateLabel: String get() = submittedAt.take(10)
    val publishedLabel: String get() = publishedIn.substringBefore('/').trim()
    val fileLabel: String
        get() = listOf(contentType.substringAfterLast('/').uppercase().ifBlank { "FILE" }, sizeLabel)
            .filter { it.isNotBlank() }
            .joinToString(" \u00b7 ")
    val sizeLabel: String
        get() = when {
            size <= 0 -> ""
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> "${size / 1024} KB"
            else -> String.format(Locale.getDefault(), "%.1f MB", size / (1024.0 * 1024.0))
        }
}

/** The upload list plus what the console needs to offer an AI review and a library table. */
data class AdminUploads(
    val uploads: List<MethodUpload> = emptyList(),
    val assistant: Boolean = false,
    val tables: List<String> = emptyList(),
)

/** What the AI read out of one submitted document. */
data class UploadAnalysis(
    val methodName: String,
    val scope: String,
    val standard: String = "",
    val groundedIn: String = "",
)

/** What the proxy reports after an approval or rejection. */
data class UploadReviewResult(
    val status: String,
    val days: Int = 0,
    val publishedIn: String = "",
) {
    val publishedLabel: String get() = publishedIn.substringBefore('/').trim()
}

/** Who an admin notification goes to. */
enum class AdminTarget(val label: String) {
    SELECTED("Selected"),
    EVERYONE("Everyone"),
    ADMINS("Admins"),
    LEVEL("One level"),
}

/** What the proxy reports back after one send. */
data class AdminSendResult(
    val targeted: Int,
    val sent: Int,
    val failed: Int,
    val skipped: List<String>,
    val failures: List<Pair<String, String>>,
) {
    val summary: String
        get() = buildString {
            if (targeted == 0) {
                append("No member with a device matched this target.")
            } else {
                append("$sent of $targeted sent")
            }
            if (failed > 0) append(" \u00b7 $failed failed")
            if (skipped.isNotEmpty()) append(" \u00b7 ${skipped.size} skipped (no device)")
        }
}

internal fun sanitizeFileName(raw: String): String {
    val cleaned = raw.trim().replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_").trim('.', ' ')
    val withExtension = if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
    return withExtension.take(120).ifBlank { "method.pdf" }
}
