package io.github.expressivevulcan.hebe

/*
 * Source of truth: VULCAN's server, which has no published schema. Every value below is copied from
 * a working client, named beside it, and must not be "improved": a tidied spelling is a request the
 * server rejects. See docs/hebe-protocol.md for where the reference clients disagree.
 */
internal object HebeProtocol {

    // wulkanowy/sdk RoutingRulesService.kt. Checked live on 2026-10-30.
    const val ROUTING_RULES_URL = "https://komponenty.vulcan.net.pl/UonetPlusMobile/RoutingRules.txt"
    const val TOKEN_PREFIX_LENGTH = 3

    // szkolny-android Utils.VulcanQrEncryptionUtils: the AES/ECB key for the QR code on VULCAN's page
    const val QR_KEY = "tDVS4ykCBBAeN33h"

    // bbrjpl1310b/iris api/_hebe.py, the newest client on the token flow (2025).
    const val APP_NAME = "DzienniczekPlus 2.0"
    const val APP_VERSION = "25.08.11 (G)"
    const val APP_VERSION_CODE = "756"

    // bbrjpl1310b/iris _http_client.py
    const val USER_AGENT = "Dart/3.8 (dart:io)"
    const val API_VERSION = 1
    const val DEVICE_OS = "Android"
    const val JSON_CONTENT_TYPE = "application/json; charset=utf-8"

    // wulkanowy/sdk RegisterRequest.kt and iris credentials/_rsa_credential.py
    const val CERTIFICATE_TYPE = "RSA_PEM"

    // bbrjpl1310b/iris api/_hebe.py. wulkanowy/sdk still posts to register/new.
    const val REGISTER_PATH = "api/mobile/register/token"

    // Status -1 messages meaning the tenant does not exist. Transaction: answered by the live server
    // on 2026-10-30. Argument: wulkanowy/sdk RegisterRepository.kt.
    val UNKNOWN_TENANT_ERRORS = listOf("TransactionException", "ArgumentException")

    // bbrjpl1310b/iris api/_base.py get_accounts
    const val ACCOUNTS_PATH = "api/mobile/register/hebe"
    const val ACCOUNTS_MODE = "2"

    // bbrjpl1310b/iris api/_base.py get_grades, relative to the unit's .../api root
    const val GRADES_PATH = "mobile/grade/byPupil"

    // bbrjpl1310b/iris api/_base.py get_schedule. Older clients merged schedule/changes by hand.
    const val TIMETABLE_PATH = "mobile/schedule/withchanges/byPupil"

    // bbrjpl1310b/iris api/_base.py get_completed_lessons, which carry each lesson's PresenceType
    const val ATTENDANCE_PATH = "mobile/lesson/byPupil"

    // Each answered status 0 on a real account on 2026-10-30. See docs/hebe-protocol.md.
    const val TIMETABLE_CHANGES_PATH = "mobile/schedule/changes/byPupil"
    const val TERM_SUMMARY_PATH = "mobile/grade/summary/byPupil"
    const val SUBJECT_AVERAGE_PATH = "mobile/grade/average/byPupil"
    const val NOTES_PATH = "mobile/note/byPupil"
    const val SCHOOL_INFO_PATH = "mobile/school/info"
    const val TEACHERS_PATH = "mobile/teacher/byPeriod"
    const val EXAMS_PATH = "mobile/exam/byPupil"
    const val VACATION_PATH = "mobile/school/vacation"
    const val LUCKY_NUMBER_PATH = "mobile/school/lucky"
    const val PRESENCE_MONTHS_PATH = "mobile/presence/stats/perMonth"

    // bbrjpl1310b/iris api/_base.py: first-page sentinels for every paged endpoint
    const val FIRST_SYNC_DATE = "1970-01-01 01:00:00"
    const val FIRST_ID = Int.MIN_VALUE
    const val PAGE_SIZE = 500

    // Not from the protocol: 10,000 rows is far past a school year, so more means a broken cursor.
    const val MAX_PAGES = 20
}
