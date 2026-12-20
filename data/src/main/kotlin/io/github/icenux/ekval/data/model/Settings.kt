package io.github.icenux.ekval.data.model

import kotlinx.serialization.Serializable

/** The kinds of audio output the app keeps a separate profile for. */
@Serializable
enum class OutputType { SPEAKER, WIRED, USB, BLUETOOTH }

/**
 * The output that plays now. Bluetooth and USB devices are told apart by their name and address,
 * as the system reports them without any permission; the speaker and wired outputs cannot be.
 */
@Serializable
data class OutputDevice(val type: OutputType, val name: String? = null, val address: String? = null) {
    /** Identifies the device, or else its output type, wherever something is kept per output. */
    val storeKey: String
        get() = key ?: type.name

    /** Identifies the device among the remembered ones; null when only its type is known. */
    val key: String?
        get() = if (name == null &&
            address == null
        ) {
            null
        } else {
            listOf(type.name, name.orEmpty(), address.orEmpty()).joinToString("|")
        }

    companion object {
        /** Keeps the name and address only where they identify a device the user plugs in or pairs. */
        fun of(type: OutputType, name: String?, address: String?): OutputDevice =
            if (type == OutputType.BLUETOOTH || type == OutputType.USB) {
                OutputDevice(
                    type,
                    name?.let(::displayName)?.takeIf { it.isNotEmpty() },
                    address?.trim()?.takeIf { it.isNotEmpty() }
                )
            } else {
                OutputDevice(type)
            }

        /**
         * The name without the markers some systems put in front of it for their own audio
         * policy: some builds report a Bluetooth headset as "dontapplycevolume" + its name.
         */
        fun displayName(name: String): String {
            val trimmed = name.trim()
            val marker = SYSTEM_MARKERS.firstOrNull { trimmed.startsWith(it, ignoreCase = true) }
            return marker?.let { trimmed.substring(it.length).trim() } ?: trimmed
        }

        private val SYSTEM_MARKERS = listOf("dontapplycevolume")
    }
}

/** The profile of one remembered device, with what is needed to show it. */
@Serializable
data class DeviceProfile(val type: OutputType, val name: String, val profile: Profile) {
    /** Identifies a device by its type and name alone, as a backup file knows it; see [Settings.waitingDevices]. */
    val nameKey: String
        get() = nameKey(type, name)

    companion object {
        /** The longest device name read from a file; Bluetooth names are at most 248 bytes. */
        const val MAX_NAME_LENGTH = 248

        /** The most device profiles a backup brings in. */
        const val MAX_FROM_FILE = 100

        /** Never equal to an [OutputDevice.key], which separates its parts with "|". */
        fun nameKey(type: OutputType, name: String): String = "${type.name}:$name"
    }
}

@Serializable
enum class ThemeChoice { SYSTEM, LIGHT, AMOLED, SAHARA, AQUA }

/** How the effect reaches the sound of other apps. */
@Serializable
enum class AttachMode {
    /** One effect per playback session announced by the playing app. */
    SESSIONS,

    /** One effect on the global output mix. */
    GLOBAL
}

/**
 * The trade-off between precision in the bass and delay: the effect works on blocks, and a
 * longer block resolves low frequencies better but delays the sound by about its length.
 */
@Serializable
enum class Resolution(val frameDurationMs: Float) {
    LOW_DELAY(20f),
    BALANCED(40f),
    PRECISE(80f),
    MOST_PRECISE(160f)
}

/**
 * A named, reusable copy of a profile. [includesEffects] says whether loading it also sets the
 * effects (the balance and every effect besides the EQ); otherwise the output keeps its own.
 */
@Serializable
data class Preset(val id: String, val name: String, val profile: Profile, val includesEffects: Boolean = true) {
    /** The profile of an output after loading this preset onto [current]. */
    fun appliedTo(current: Profile): Profile =
        if (includesEffects) profile else profile.copy(balance = current.balance, effects = current.effects)

    companion object {
        /** The longest name the app gives a preset; longer names from files are cut to it. */
        const val MAX_NAME_LENGTH = 60

        /** The most presets of the user's own a backup or a sync file brings in. */
        const val MAX_OWN = 200
    }
}

/** Everything the app remembers. */
@Serializable
data class Settings(
    val schemaVersion: Int = CURRENT_SCHEMA,
    /** The main switch of the effect. */
    val enabled: Boolean = false,
    /** Per output type; for Bluetooth and USB also the starting point of devices not seen before. */
    val profiles: Map<OutputType, Profile> = emptyMap(),
    /** Remembered Bluetooth and USB devices, by [OutputDevice.key]. */
    val devices: Map<String, DeviceProfile> = emptyMap(),
    val presets: List<Preset> = emptyList(),
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val startOnBoot: Boolean = true,
    val attachMode: AttachMode = AttachMode.SESSIONS,
    val resolution: Resolution = Resolution.BALANCED,
    /** The app has explained and asked for the notification permission once; it does not nag again. */
    val notificationsAsked: Boolean = false,
    /** The level meter above the bands; it needs the microphone permission, so it starts off. */
    val levelMeter: Boolean = false,
    /** Android may copy these settings to the user's cloud backup. */
    val autoBackup: Boolean = true,
    /** When each profile and preset last changed, by sync key; see [io.github.icenux.ekval.data.sync.SyncKey]. */
    val changes: Map<String, Long> = emptyMap(),
    /** When a profile or preset was deleted, so that a sync does not bring it back. */
    val removed: Map<String, Long> = emptyMap(),
    /** The preset last loaded or saved on each output, by [OutputDevice.storeKey]; kept on this device only. */
    val activePresets: Map<String, String> = emptyMap(),
    /**
     * Device profiles from a restored backup for devices this phone has not remembered yet, by
     * [DeviceProfile.nameKey]. The first device of that type and name that plays starts with it
     * and keeps it as its own ([adoptingWaiting]). Kept on this device only.
     */
    val waitingDevices: Map<String, DeviceProfile> = emptyMap()
) {
    /** The id of the preset last loaded or saved on [device], if any. */
    fun activePresetFor(device: OutputDevice): String? = activePresets[device.storeKey]

    fun withActivePreset(device: OutputDevice, id: String): Settings =
        copy(activePresets = activePresets + (device.storeKey to id))

    /** Removes preset [id] and forgets it on every output it was active on. */
    fun withoutPreset(id: String): Settings = copy(
        presets = presets.filterNot { it.id == id },
        activePresets = activePresets.filterValues { it != id }
    )

    /**
     * Forgets the remembered device [key] together with the preset last active on it and a profile
     * from a backup that waits for a device of the same name; [key] may also name such a waiting profile.
     */
    fun withoutDevice(key: String): Settings = copy(
        devices = devices - key,
        activePresets = activePresets - key,
        waitingDevices = waitingDevices - key - setOfNotNull(devices[key]?.nameKey)
    )

    /**
     * Remembered devices known by their real name, one per type and name, and the profiles that wait
     * for a device: what a backup file can hold about devices. Never an address.
     */
    fun namedDevices(): List<DeviceProfile> {
        val remembered = devices.toSortedMap().filter { (key, device) -> isNamed(key, device) }.values
        return (remembered + waitingDevices.toSortedMap().values).distinctBy { it.nameKey }
    }

    /**
     * Gives [restored] device profiles to the remembered devices of the same type and name; those
     * that match none wait in [waitingDevices] for the first such device to play.
     */
    fun withRestoredDevices(restored: List<DeviceProfile>): Settings {
        val devices = devices.toMutableMap()
        val waiting = waitingDevices.toMutableMap()
        for (entry in restored) {
            val matching = devices.filter { (key, device) -> isNamed(key, device) && device.nameKey == entry.nameKey }
            if (matching.isEmpty()) {
                waiting[entry.nameKey] = entry
            } else {
                matching.forEach { (key, device) -> devices[key] = device.copy(profile = entry.profile) }
                waiting.remove(entry.nameKey)
            }
        }
        return copy(devices = devices, waitingDevices = waiting)
    }

    /** The profile from a backup that waits for [device], when the device is not remembered yet. */
    fun waitingFor(device: OutputDevice): DeviceProfile? {
        val key = device.key ?: return null
        val name = device.name ?: return null
        return if (key in devices) null else waitingDevices[DeviceProfile.nameKey(device.type, name)]
    }

    /** Remembers [device] with the profile that waited for it; unchanged when none waits. */
    fun adoptingWaiting(device: OutputDevice): Settings {
        val waiting = waitingFor(device) ?: return this
        val key = device.key ?: return this
        return copy(devices = devices + (key to waiting), waitingDevices = waitingDevices - waiting.nameKey)
    }

    /** The profile of [output]; an output that was never set up plays without effect. */
    fun profileFor(output: OutputType): Profile = profiles[output] ?: Profile()

    fun withProfile(output: OutputType, profile: Profile): Settings = copy(profiles = profiles + (output to profile))

    /** The remembered profile of [device], else one a backup keeps waiting for it, else its output type's. */
    fun profileFor(device: OutputDevice): Profile =
        device.key?.let { devices[it]?.profile } ?: waitingFor(device)?.profile ?: profileFor(device.type)

    /** Stores [profile] for [device] itself when it can be told apart, else for its output type. */
    fun withProfile(device: OutputDevice, profile: Profile): Settings {
        val key = device.key ?: return withProfile(device.type, profile)
        val name = device.name ?: device.address.orEmpty()
        val waiting = waitingFor(device)?.nameKey
        return copy(
            devices = devices + (key to DeviceProfile(device.type, name, profile)),
            waitingDevices = if (waiting == null) waitingDevices else waitingDevices - waiting
        )
    }

    companion object {
        const val CURRENT_SCHEMA = 1

        /**
         * A remembered Bluetooth or USB device whose name the system reported; without one the
         * app shows its address in place of the name, which must never leave the phone.
         */
        private fun isNamed(key: String, device: DeviceProfile): Boolean =
            (device.type == OutputType.BLUETOOTH || device.type == OutputType.USB) &&
                device.name.isNotEmpty() &&
                key.startsWith("${device.type.name}|${device.name}|")
    }
}
