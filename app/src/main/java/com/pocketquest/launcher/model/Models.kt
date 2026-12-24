package com.pocketquest.launcher.model

import java.util.Locale
import kotlin.math.roundToInt

/** One launchable activity. [key] is stable across launches: "package/class#userSerial". */
data class AppEntry(
    val key: String,
    val label: String,
    val packageName: String,
    val className: String,
    val userSerial: Long,
    val launches: Int = 0,
) {
    val level: Int get() = Leveling.levelFor(launches)
    val expPercent: Int get() = Leveling.progressPercent(launches)
    val displayName: String get() = label.uppercase()
}

/**
 * An app shortcut, shown in MAGIC as one of a party member's skills ("New message",
 * "Navigate home"). [key] is "package/id#userSerial"; [iconStamp] changes when the icon does.
 */
data class AppShortcut(
    val key: String,
    val appKey: String,
    val packageName: String,
    val id: String,
    val userSerial: Long,
    val label: String,
    val iconStamp: Long = 0,
)

/** What MAGIC knows about the party's app shortcuts. */
sealed interface Skills {
    data object Loading : Skills

    /** Android only shares app shortcuts with the default home app. */
    data object NotHome : Skills

    /** Shortcuts per party member's [AppEntry.key]; members without any are left out. */
    data class Known(val byApp: Map<String, List<AppShortcut>>) : Skills
}

/** The big windows. [command] ones have a row in the home screen's command window. */
enum class Menu(val command: Boolean = true) {
    ITEMS, MAGIC, EQUIP, STATUS, CONFIG,

    /** The notifications: opened by a swipe down or by GOLD. */
    LETTERS(command = false),
}

/** Window colors. Values are ARGB. */
enum class WindowPalette(val label: String, val top: Long, val bottom: Long) {
    AZURE("AZURE", 0xFF101850, 0xFF3048B8),
    EMBER("EMBER", 0xFF3A0C12, 0xFFA8302C),
    MOSS("MOSS", 0xFF0C2A16, 0xFF1F6A38),
    DUSK("DUSK", 0xFF1C0C3A, 0xFF5E34A0),
    SLATE("SLATE", 0xFF1A1E2C, 0xFF4A5470),
    ROSE("ROSE", 0xFF3A0C2A, 0xFF9C2E68),
}

/** EQUIP > SCENE: the land under the sky. */
enum class Land(val label: String) { PEAKS("PEAKS"), SEA("SEA"), DESERT("DESERT"), FOREST("FOREST"), TOWN("TOWN") }

/** What the live wallpaper did while it was last on screen. EQUIP tells, to find out why one stands still. */
enum class LiveRun(val label: String) {
    MOVED("LIVE moved when last on screen"),
    ONCE("LIVE painted one picture and stopped"),
    LESS_MOTION("LIVE stands still: less motion is on"),
    COVERED("LIVE rested behind this screen"),
    NOT_DRAWN("LIVE could not draw on this phone"),
}

/** How smoothly the live wallpaper last moved: pictures [perSecond], and how long one took. */
data class LivePace(val perSecond: Float, val paintMillis: Int, val slowCanvas: Boolean) {
    val label: String
        get() {
            val often = if (perSecond < 3) String.format(Locale.US, "%.1f", perSecond) else "${perSecond.roundToInt()}"
            return "LIVE moved $often times a second, $paintMillis ms each" + if (slowCanvas) " (slow canvas)" else ""
        }
}

/** EQUIP > SKY: the time of day behind the windows. */
enum class Sky(val label: String) {
    /** The sun and moon follow the phone's clock, and the weather shows if it is on. */
    TIME("TIME"),

    /** Always a clear, starry night. */
    NIGHT("NIGHT"),
}

enum class Spell(val title: String, val description: String) {
    LIGHT("LIGHT", "Toggle the flashlight"),
    ALARM("ALARM", "Set a new alarm"),
    SNAP("SNAP", "Open the camera, ready to shoot"),
    SCRY("SCRY", "Search the web"),
    SUMMON("SUMMON", "Open the dialer"),
}

enum class ItemAction(val title: String) {
    USE("USE"), EQUIP("EQUIP"), REMOVE("REMOVE"), INFO("INFO"), DROP("DROP"),

    /** Keep an app out of ITEMS; it stays installed. */
    HIDE("HIDE"),
    UNHIDE("SHOW"),
}

/** How much moves on screen: typing text, blinking, bobbing and the launch wipe. */
enum class Motion(val label: String) {
    /** Follow Android's "Remove animations" accessibility setting. */
    AUTO("AUTO"),
    FULL("FULL"),
    LESS("LESS"),
}

data class Settings(
    val palette: WindowPalette = WindowPalette.AZURE,
    val crt: Boolean = true,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val singleTapLaunch: Boolean = false,
    val pixelIcons: Boolean = true,
    val stepGoal: Int = 8000,
    /** Turn the home screen with the phone (when Android's auto-rotate is on), or keep it upright. */
    val rotate: Boolean = true,
    val motion: Motion = Motion.AUTO,
    /** Opening ITEMS puts the cursor in FIND ITEM and brings up the keyboard. */
    val searchKeyboard: Boolean = true,
    val land: Land = Land.PEAKS,
    val sky: Sky = Sky.TIME,
    /** Show the real weather in the sky. Goes online with the rough location, so off until asked for. */
    val weather: Boolean = false,
    /** Party members on the home screen: one of [PARTY_SIZES]. */
    val partySize: Int = 4,
    /** A double tap on the home screen's sky locks the phone (needs the lock service). */
    val doubleTapLock: Boolean = false,
    /** Show the song that is playing. */
    val bard: Boolean = true,
    /** A swipe down opens LETTERS; off, it pulls down Android's own shade. */
    val letters: Boolean = true,
    /** Show the Hijri date under the ordinary one. */
    val hijri: Boolean = false,
    /** Days to move the Hijri date by, for places where the month starts by sighting the moon. */
    val hijriOffset: Int = 0,
) {
    /** Whether to keep still, given Android's own "Remove animations" setting. */
    fun reduceMotion(system: Boolean): Boolean = when (motion) {
        Motion.AUTO -> system
        Motion.FULL -> false
        Motion.LESS -> true
    }

    companion object {
        /** The Hijri date can move this many days either way. */
        const val MAX_HIJRI_OFFSET = 2

        fun clampHijriOffset(days: Int): Int = days.coerceIn(-MAX_HIJRI_OFFSET, MAX_HIJRI_OFFSET)

        val PARTY_SIZES = listOf(4, 6, 8)

        /** The allowed party size nearest to [size]. */
        fun clampPartySize(size: Int): Int = PARTY_SIZES.minBy { kotlin.math.abs(it - size) }

        const val MIN_STEP_GOAL = 2_000
        const val MAX_STEP_GOAL = 20_000
        const val STEP_GOAL_STEP = 1_000

        /** Rounds to the nearest 1,000 and keeps the goal in range. */
        fun clampStepGoal(goal: Int): Int =
            (((goal + STEP_GOAL_STEP / 2) / STEP_GOAL_STEP) * STEP_GOAL_STEP).coerceIn(MIN_STEP_GOAL, MAX_STEP_GOAL)
    }
}

sealed interface StepsState {
    data class Count(val steps: Int) : StepsState
    data object NeedsPermission : StepsState
    data object NoSensor : StepsState
}

sealed interface QuestState {
    data class Next(val title: String, val beginMillis: Long, val eventId: Long) : QuestState
    data object NoneToday : QuestState
    data object NeedsPermission : QuestState
}

/** The song that is playing, or on pause, and the app that plays it. */
data class Bard(val title: String, val artist: String, val playing: Boolean, val packageName: String)

data class Hud(
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val steps: StepsState = StepsState.NeedsPermission,
    /** Unread notifications, or null while notification access is off. */
    val gold: Int? = null,
    /** Unread notifications per app ("package#userSerial"). */
    val goldByApp: Map<String, Int> = emptyMap(),
    val quest: QuestState = QuestState.NeedsPermission,
    /** Null while no player is active, notification access is off, or EQUIP > BARD is. */
    val bard: Bard? = null,
) {
    /** Unread notifications from [app]'s package in its profile. */
    fun goldFor(app: AppEntry): Int = goldByApp["${app.packageName}#${app.userSerial}"] ?: 0
}

data class LogEntry(val time: String, val appKey: String, val text: String)

data class UiState(
    val loading: Boolean = true,
    val apps: List<AppEntry> = emptyList(),
    val party: List<AppEntry> = emptyList(),
    /** Index into [party] the cursor is on, or -1 for none. */
    val partyCursor: Int = 0,
    val menu: Menu? = null,
    val itemCursor: String? = null,
    val query: String = "",
    /** The app whose long-press action window is open. */
    val actionTarget: AppEntry? = null,
    val settings: Settings = Settings(),
    val hud: Hud = Hud(),
    val message: String = "",
    /** The guide has more to say: tapping the dialogue box shows the next page or finishes. */
    val dialogueContinues: Boolean = false,
    val log: List<LogEntry> = emptyList(),
    /** Keys of apps kept out of ITEMS. */
    val hidden: Set<String> = emptySet(),
    /** ITEMS lists hidden apps too (dimmed). */
    val showHidden: Boolean = false,
    val pouches: List<Pouch> = emptyList(),
    /** The pouch ITEMS shows, by id; null for the whole bag. */
    val openPouch: Int? = null,
    /** The open pouch's name is being edited. */
    val editingPouch: Boolean = false,
    /** The long-press window lists the pouches. */
    val choosingPouch: Boolean = false,
    /** The window that asks for a yes before Android is asked for access. */
    val consent: Consent? = null,
    val launching: AppEntry? = null,
    val torchOn: Boolean = false,
    /** The notifications, while LETTERS is open; null until they are read, and whenever it is closed. */
    val letters: List<Letter>? = null,
    /** The letter that is unfolded, by key. */
    val letterCursor: String? = null,
    val reply: Reply? = null,
    val skills: Skills = Skills.Loading,
    /** Pocket Quest is the phone's home app; null until Android has said. */
    val isHomeApp: Boolean? = null,
    /** The last weather report, which may be old; null while the weather is off or not known yet. */
    val weather: Weather? = null,
    /** What the live wallpaper did when it was last on screen; null if it has not been since the app started. */
    val liveRun: LiveRun? = null,
    /** How fast it moved then; null until it has moved for a few seconds. */
    val livePace: LivePace? = null,
    /** Android's "Remove animations" is on. */
    val systemReducedMotion: Boolean = false,
    /** The full-color widget screen is showing instead of the 16-bit one. */
    val portalOpen: Boolean = false,
    /** The last change of [portalOpen] should not animate: the player came home from another app. */
    val portalInstant: Boolean = false,
    /** PORTAL's widgets, in the order the grid places them. */
    val widgets: List<PlacedWidget> = emptyList(),
    /** The widget picker is open over PORTAL. */
    val pickingWidget: Boolean = false,
    /** Widgets on offer; null while they are being read. */
    val widgetChoices: List<WidgetChoice>? = null,
    /** The widget whose hold sheet is open. */
    val heldWidget: Int? = null,
) {
    /** How the live wallpaper did, for EQUIP; null if it has not been on screen yet. */
    val liveReport: String?
        get() = livePace?.takeIf { liveRun == LiveRun.MOVED }?.label ?: liveRun?.label

    /** True when text should appear at once and nothing should blink, bob or wipe. */
    val reduceMotion: Boolean
        get() = settings.reduceMotion(systemReducedMotion)

    /** The apps ITEMS lists: hidden ones only while [showHidden] is on. */
    val bagApps: List<AppEntry>
        get() = if (showHidden || hidden.isEmpty()) apps else apps.filter { it.key !in hidden }

    /** How many installed apps are hidden. */
    val hiddenCount: Int
        get() = if (hidden.isEmpty()) 0 else apps.count { it.key in hidden }

    val filteredApps: List<AppEntry>
        get() {
            val q = query.trim()
            // A search looks through the whole bag, whichever pouch is open.
            if (q.isNotEmpty()) return Search.rank(bagApps, q)
            val pouch = pouches.firstOrNull { it.id == openPouch } ?: return bagApps
            return bagApps.filter { it.key in pouch.keys }
        }

    /** The app that sent [letter], if it is one of those in ITEMS. */
    fun appOf(letter: Letter): AppEntry? = apps.firstOrNull { it.packageName == letter.packageName && it.userSerial == letter.userSerial }

    /** What LETTERS lists: not the player BARD already shows, with buttons of its own. */
    val shownLetters: List<Letter>?
        get() = letters?.filterNot { it.media && it.packageName == hud.bard?.packageName }

    /** This state with every 16-bit window closed. */
    fun home() = copy(
        menu = null, actionTarget = null, itemCursor = null, query = "", showHidden = false,
        openPouch = null, editingPouch = false, choosingPouch = false,
        letters = null, letterCursor = null, reply = null, consent = null,
    )
}

sealed interface UiEvent {
    data class TapParty(val index: Int) : UiEvent
    data class LongPress(val app: AppEntry) : UiEvent
    data class TapItem(val app: AppEntry) : UiEvent
    data class OpenMenu(val menu: Menu) : UiEvent
    data object Back : UiEvent

    /** The answers to [UiState.consent]. */
    data object Agree : UiEvent
    data object Decline : UiEvent
    data class Act(val action: ItemAction, val app: AppEntry?) : UiEvent
    data class Query(val text: String) : UiEvent
    data object ToggleShowHidden : UiEvent

    /** Show one pouch in ITEMS, or with null the whole bag. */
    data class OpenPouch(val id: Int?) : UiEvent

    /** A new pouch, holding [app] if there is one. */
    data class NewPouch(val app: AppEntry? = null) : UiEvent
    data object ToggleEditPouch : UiEvent
    data class RenamePouch(val id: Int, val name: String) : UiEvent
    data class DeletePouch(val id: Int) : UiEvent
    data object ToggleChoosePouch : UiEvent

    /** Put [app] in a pouch, or take it out again. */
    data class TogglePouch(val app: AppEntry, val id: Int) : UiEvent

    /** The keyboard's Go key in FIND ITEM: use the best match. */
    data object UseTopResult : UiEvent
    data class SetSearchKeyboard(val on: Boolean) : UiEvent
    data class Cast(val spell: Spell) : UiEvent
    data class SetPalette(val palette: WindowPalette) : UiEvent
    data class SetCrt(val on: Boolean) : UiEvent
    data class SetLand(val land: Land) : UiEvent
    data class SetSky(val sky: Sky) : UiEvent
    data class SetWeather(val on: Boolean) : UiEvent

    /** Android's preview of the live wallpaper, from which it can go on the lock screen. */
    data object UseLiveWallpaper : UiEvent

    /** A picture of the scenery, as it is now, on the lock screen. */
    data object UseLockPicture : UiEvent
    data class SetSound(val on: Boolean) : UiEvent
    data class SetHaptics(val on: Boolean) : UiEvent
    data class SetSingleTap(val on: Boolean) : UiEvent
    data class SetPixelIcons(val on: Boolean) : UiEvent
    data class SetRotate(val on: Boolean) : UiEvent
    data class SetPartySize(val size: Int) : UiEvent
    data class SetDoubleTapLock(val on: Boolean) : UiEvent
    data class SetBard(val on: Boolean) : UiEvent

    /** The song: opens its player, or explains notification access when that is off. */
    data object TapBard : UiEvent
    data object BardPlayPause : UiEvent
    data object BardNext : UiEvent
    data object BardPrevious : UiEvent

    /** A double tap on the home screen, away from any window. */
    data object DoubleTapHome : UiEvent
    data class SetMotion(val motion: Motion) : UiEvent

    /** The XP goal; the ViewModel keeps it between [Settings.MIN_STEP_GOAL] and [Settings.MAX_STEP_GOAL]. */
    data class SetStepGoal(val goal: Int) : UiEvent
    data class SetHijri(val on: Boolean) : UiEvent

    /** Days to move the Hijri date by; the ViewModel keeps it within [Settings.MAX_HIJRI_OFFSET]. */
    data class SetHijriOffset(val days: Int) : UiEvent
    data object TapQuest : UiEvent
    data object TapGold : UiEvent
    data object TapSteps : UiEvent
    data object TapTime : UiEvent
    data object TapHp : UiEvent

    /** A swipe down on the home screen: LETTERS, or Android's notification shade. */
    data object SwipeDown : UiEvent
    data class SetLetters(val on: Boolean) : UiEvent

    /** Android's own shade, from the button in LETTERS. */
    data object OpenShade : UiEvent
    data class TapLetter(val key: String) : UiEvent
    data class HoldLetter(val key: String) : UiEvent
    data class OpenLetter(val key: String) : UiEvent
    data class PressLetterAction(val key: String, val action: LetterAction) : UiEvent
    data class DismissLetter(val key: String) : UiEvent
    data object DismissAllLetters : UiEvent
    data class StartReply(val key: String) : UiEvent
    data class EditReply(val text: String) : UiEvent
    data object SendReply : UiEvent
    data object SetAsHome : UiEvent
    data object OpenPrivacy : UiEvent
    data object AdvanceDialogue : UiEvent
    data class UseSkill(val skill: AppShortcut) : UiEvent

    data object OpenPortal : UiEvent
    data object ClosePortal : UiEvent
    data object PickWidget : UiEvent
    data class AddWidget(val choice: WidgetChoice) : UiEvent
    data class HoldWidget(val id: Int) : UiEvent
    data class ResizeWidget(val id: Int, val spanX: Int, val spanY: Int) : UiEvent

    /** Earlier (negative) or later in PORTAL's order. */
    data class MoveWidget(val id: Int, val by: Int) : UiEvent
    data class OpenWidgetSettings(val id: Int) : UiEvent
    data class RemoveWidget(val id: Int) : UiEvent

    /** The A–Z strip in ITEMS jumped to [letter]; the list scrolls itself, this only plays the blip. */
    data class Jump(val letter: Char) : UiEvent
}

/** One-off actions the Activity performs (they need an Activity context). */
sealed interface Effect {
    data class Launch(val app: AppEntry) : Effect
    data class LaunchSkill(val skill: AppShortcut, val app: AppEntry) : Effect
    data class ShowInfo(val app: AppEntry) : Effect
    data class Uninstall(val app: AppEntry) : Effect
    data class CastSpell(val spell: Spell) : Effect
    data class RequestPermission(val permission: String) : Effect
    data object OpenNotificationAccess : Effect
    data object OpenHomeSettings : Effect

    /** The privacy policy, on the web. */
    data object OpenPrivacy : Effect
    data class OpenQuest(val eventId: Long?) : Effect
    data object OpenLiveWallpaper : Effect
    data object OpenClock : Effect
    data object OpenBattery : Effect
    data object ExpandNotifications : Effect
    data class OpenLetter(val key: String) : Effect
    data class PressLetterAction(val key: String, val action: LetterAction) : Effect
    data class SendReply(val key: String, val text: String) : Effect
    data object LockScreen : Effect
    data object OpenAccessibilitySettings : Effect

    /** Ask Android to let this launcher show [choice] as widget [id]. */
    data class AskForWidget(val id: Int, val choice: WidgetChoice) : Effect
    data class SetUpWidget(val id: Int) : Effect
}
