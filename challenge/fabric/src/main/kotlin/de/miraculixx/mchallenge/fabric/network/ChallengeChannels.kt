package de.miraculixx.mchallenge.fabric.network

import de.miraculixx.challenge.api.modules.challenges.ChallengeStatus
import de.miraculixx.mchallenge.fabric.display.CueData
import de.miraculixx.mchallenge.fabric.display.DisplayData
import de.miraculixx.mchallenge.fabric.display.StatusTitle
import de.miraculixx.mutils.fabric.network.Channel
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

@Serializable
data class ChallengeState(val id: String, val active: Boolean, val favorite: Boolean, val values: Map<String, String>)

/** @param open false to only refresh a menu that is already open */
@Serializable
data class MenuState(
    val open: Boolean,
    val status: ChallengeStatus,
    val premium: Boolean,
    val challenges: List<ChallengeState>,
    val history: List<String>,
    val devPremium: Boolean = false,
    val startErrors: List<String> = emptyList()
)

@Serializable
enum class MenuActionType { TOGGLE, FAVORITE, SET, RESET, START, STOP, PAUSE, RESUME }

@Serializable
data class MenuAction(val type: MenuActionType, val challenge: String = "", val setting: String = "", val value: String = "")

/** @param auto the server wants to log in without being asked to, only allowed in singleplayer */
@Serializable
data class LoginRequest(val auto: Boolean)

@Serializable
enum class LoginError { CANCELLED, MOJANG, REJECTED, UNREACHABLE }

@Serializable
data class LoginAnswer(val token: String? = null, val error: LoginError? = null) {
    override fun toString() = "LoginAnswer(error=$error)"
}

object ChallengeChannels {
    val MENU = Channel("mchallenge:menu", serializer<MenuState>())
    val MENU_ACTION = Channel("mchallenge:menu_action", serializer<MenuAction>())
    val HELP = Channel("mchallenge:help", serializer<Boolean>())
    val DISPLAY = Channel("mchallenge:display", serializer<DisplayData>())
    val DISPLAY_HIDE = Channel("mchallenge:display_hide", serializer<String>())
    val CUE = Channel("mchallenge:cue", serializer<CueData>())
    val STATUS_TITLE = Channel("mchallenge:status_title", serializer<StatusTitle>())
    val CHALLENGE_SYNC = Channel("mchallenge:challenge_sync", serializer<ChallengeSync>())
    val CHALLENGE_STOP = Channel("mchallenge:challenge_stop", serializer<String>())
    val CHALLENGE_STATE = Channel("mchallenge:challenge_state", serializer<ChallengeMessage>())
    val CHALLENGE_EVENT = Channel("mchallenge:challenge_event", serializer<ChallengeMessage>())
    val CHALLENGE_REQUEST = Channel("mchallenge:challenge_request", serializer<ChallengeMessage>())
    val LOGIN_REQUEST = Channel("mchallenge:login_request", serializer<LoginRequest>())
    val LOGIN_ANSWER = Channel("mchallenge:login_answer", serializer<LoginAnswer>())
}
