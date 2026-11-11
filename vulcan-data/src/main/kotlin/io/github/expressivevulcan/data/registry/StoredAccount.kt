package io.github.expressivevulcan.data.registry

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One row per paired account: where its database lives and which keystore alias protects its secrets. Unknown stays null. */
@Entity(tableName = "stored_account")
data class StoredAccount(
    @PrimaryKey val id: String,
    val pupilId: Int,
    val unitId: Int,
    val tenantUrl: String,
    val loginId: Int?,
    val pupilName: String,
    val classDisplay: String?,
    val databaseName: String,
    val keyAlias: String,
    val isParent: Boolean?,
    val picturePath: String?,
    val position: Int,
)

/** A single-row table: [slot] is always 0, so there is at most one active account. */
@Entity(tableName = "active_account")
data class ActiveAccountRow(
    @PrimaryKey val slot: Int = 0,
    val accountId: String,
)
