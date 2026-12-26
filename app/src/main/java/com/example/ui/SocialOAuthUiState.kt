package com.example.ui

import com.example.data.BrokerCommentItem
import com.example.data.BrokerInsightsResult
import com.example.data.BrokerLogEntry
import com.example.data.ManagedAccountOption
import com.example.data.SocialPlatform
import com.example.data.YouTubeChannelSummary
import com.example.data.YouTubeUploadResult
import com.example.data.YouTubeVideoSummary

/**
 * Live OAuth/API state for the owner's 4 primary social platforms.
 * Holds only non-secret UI summaries — OAuth access tokens stay encrypted
 * inside Android Keystore via SecureTokenStore.
 */
data class YouTubeAccountUiState(
    val authorizedLocally: Boolean = false,
    val loading: Boolean = false,
    val uploading: Boolean = false,
    val uploadProgressPct: Int = 0,
    val channel: YouTubeChannelSummary? = null,
    val videos: List<YouTubeVideoSummary> = emptyList(),
    val comments: List<BrokerCommentItem> = emptyList(),
    val grantedScopes: List<String> = emptyList(),
    val lastError: String? = null,
    val lastUploadResult: YouTubeUploadResult? = null,
)

data class SocialOAuthUiState(
    val brokerBaseUrl: String = "",
    val brokerBusyPlatform: SocialPlatform? = null,
    val availableAccounts: Map<SocialPlatform, List<ManagedAccountOption>> = emptyMap(),
    val selectedAccountIds: Map<SocialPlatform, String> = emptyMap(),
    val insightsByPlatform: Map<SocialPlatform, BrokerInsightsResult> = emptyMap(),
    val commentsByPlatform: Map<SocialPlatform, List<BrokerCommentItem>> = emptyMap(),
    val logsByPlatform: Map<SocialPlatform, List<BrokerLogEntry>> = emptyMap(),
    val brokerErrors: Map<SocialPlatform, String> = emptyMap(),
    val youtube: YouTubeAccountUiState = YouTubeAccountUiState(),
)
