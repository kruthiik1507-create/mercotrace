package com.mercotrace.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ───────── Auth ─────────
@Serializable
data class LoginRequest(val username: String, val password: String, val client: String = "android")

@Serializable
data class RefreshRequest(@SerialName("refresh_token") val refreshToken: String)

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in") val expiresIn: Int,
    @SerialName("refresh_token") val refreshToken: String? = null,
    val user: User,
)

@Serializable
data class ChangePasswordRequest(
    @SerialName("current_password") val currentPassword: String,
    @SerialName("new_password") val newPassword: String,
)

// ───────── Users / mandis ─────────
@Serializable
data class Mandi(val id: Int, val name: String, val location: String? = null)

@Serializable
data class User(
    val id: Int,
    val username: String,
    @SerialName("full_name") val fullName: String,
    val email: String? = null,
    val phone: String? = null,
    val role: String,
    @SerialName("is_active") val isActive: Boolean,
    @SerialName("last_login_at") val lastLoginAt: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    val version: Int,
    val mandis: List<Mandi> = emptyList(),
) {
    val isAdmin get() = role == "admin"
}

@Serializable
data class UserList(val items: List<User>, val total: Int)

@Serializable
data class UserCreate(
    val username: String,
    val password: String,
    @SerialName("full_name") val fullName: String,
    val email: String?,
    val phone: String?,
    val role: String,
    @SerialName("is_active") val isActive: Boolean,
    @SerialName("mandi_ids") val mandiIds: List<Int>,
)

@Serializable
data class UserUpdate(
    val version: Int,
    @SerialName("full_name") val fullName: String,
    val email: String?,
    val phone: String?,
    val role: String,
    @SerialName("is_active") val isActive: Boolean,
    @SerialName("mandi_ids") val mandiIds: List<Int>,
    val password: String? = null,
)

// ───────── Commodities ─────────
@Serializable
data class DeductionRule(
    @SerialName("min_kg") val minKg: Double,
    @SerialName("max_kg") val maxKg: Double,
    @SerialName("deduct_kg") val deductKg: Double,
)

@Serializable
data class RoundoffBand(
    @SerialName("from_decimal") val fromDecimal: Double,
    @SerialName("to_decimal") val toDecimal: Double,
    val target: Double,
)

@Serializable
data class Commodity(
    val id: Int,
    @SerialName("mandi_id") val mandiId: Int,
    val name: String,
    @SerialName("rate_unit_kg") val rateUnitKg: Double? = null,
    @SerialName("min_weight_kg") val minWeightKg: Double? = null,
    @SerialName("max_weight_kg") val maxWeightKg: Double? = null,
    @SerialName("commission_pct") val commissionPct: Double = 0.0,
    @SerialName("user_fee_pct") val userFeePct: Double = 0.0,
    @SerialName("gst_enabled") val gstEnabled: Boolean = false,
    @SerialName("hsn_code") val hsnCode: String? = null,
    @SerialName("gst_rate_pct") val gstRatePct: Double? = null,
    @SerialName("bill_prefix") val billPrefix: String? = null,
    @SerialName("deduction_enabled") val deductionEnabled: Boolean = false,
    @SerialName("roundoff_enabled") val roundoffEnabled: Boolean = false,
    @SerialName("hamali_enabled") val hamaliEnabled: Boolean = false,
    @SerialName("hamali_rate_per_bag") val hamaliRatePerBag: Double? = null,
    @SerialName("deduction_rules") val deductionRules: List<DeductionRule> = emptyList(),
    @SerialName("roundoff_bands") val roundoffBands: List<RoundoffBand> = emptyList(),
    val version: Int,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class CommodityStats(
    val commodities: Int,
    @SerialName("with_hsn") val withHsn: Int,
    @SerialName("deduction_enabled") val deductionEnabled: Int,
    @SerialName("hamali_enabled") val hamaliEnabled: Int,
)

@Serializable
data class CommodityList(val items: List<Commodity>, val stats: CommodityStats)

@Serializable
data class CommodityCreate(@SerialName("mandi_id") val mandiId: Int, val name: String)

@Serializable
data class CommodityUpdate(
    val version: Int,
    val name: String,
    @SerialName("rate_unit_kg") val rateUnitKg: Double?,
    @SerialName("min_weight_kg") val minWeightKg: Double?,
    @SerialName("max_weight_kg") val maxWeightKg: Double?,
    @SerialName("commission_pct") val commissionPct: Double,
    @SerialName("user_fee_pct") val userFeePct: Double,
    @SerialName("gst_enabled") val gstEnabled: Boolean,
    @SerialName("hsn_code") val hsnCode: String?,
    @SerialName("gst_rate_pct") val gstRatePct: Double?,
    @SerialName("bill_prefix") val billPrefix: String?,
    @SerialName("deduction_enabled") val deductionEnabled: Boolean,
    @SerialName("roundoff_enabled") val roundoffEnabled: Boolean,
    @SerialName("hamali_enabled") val hamaliEnabled: Boolean,
    @SerialName("hamali_rate_per_bag") val hamaliRatePerBag: Double?,
    @SerialName("deduction_rules") val deductionRules: List<DeductionRule>,
    @SerialName("roundoff_bands") val roundoffBands: List<RoundoffBand>,
)

// ───────── Dashboard ─────────
@Serializable
data class DayCount(val date: String, val label: String, val count: Int)

@Serializable
data class RoleCount(val role: String, val count: Int)

@Serializable
data class ConfigCount(val key: String, val label: String, val count: Int)

@Serializable
data class ActivityItem(
    val id: Int,
    val action: String,
    @SerialName("entity_type") val entityType: String,
    @SerialName("entity_id") val entityId: Int? = null,
    val summary: String,
    val client: String? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class Dashboard(
    val user: User,
    val mandi: Mandi? = null,
    val totals: Map<String, Int>,
    @SerialName("activity_by_day") val activityByDay: List<DayCount>,
    @SerialName("profiles_by_role") val profilesByRole: List<RoleCount>,
    @SerialName("commodity_config") val commodityConfig: List<ConfigCount>,
    @SerialName("recent_activity") val recentActivity: List<ActivityItem>,
)

// ───────── Realtime ─────────
@Serializable
data class RealtimeEvent(
    val id: String? = null,
    val type: String,
    val entity: String? = null,
    @SerialName("entity_id") val entityId: Int? = null,
    @SerialName("mandi_id") val mandiId: Int? = null,
    val version: Int? = null,
    val origin: String? = null,
    @SerialName("actor_id") val actorId: Int? = null,
)

@Serializable
data class ErrorBody(val detail: String? = null)
