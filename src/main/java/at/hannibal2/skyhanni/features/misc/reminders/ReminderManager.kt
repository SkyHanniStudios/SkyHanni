package at.hannibal2.skyhanni.features.misc.reminders

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.TimeUtils
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.TimeUtils.minutes
import at.hannibal2.skyhanni.utils.chat.TextHelper
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.chat.TextHelper.send
import at.hannibal2.skyhanni.utils.chat.TextHelper.wrap
import at.hannibal2.skyhanni.utils.compat.command
import at.hannibal2.skyhanni.utils.compat.hover
import at.hannibal2.skyhanni.utils.compat.suggest
import net.minecraft.network.chat.Component
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object ReminderManager {
    private const val REMINDERS_PER_PAGE = 10

    // Random numbers chosen, this will be used to delete the old list and action messages
    private val REMINDERS_LIST_ID = ChatUtils.getUniqueMessageId()
    private val REMINDERS_ACTION_ID = ChatUtils.getUniqueMessageId()
    private val REMINDERS_MESSAGE_ID = ChatUtils.getUniqueMessageId()

    private val storage get() = SkyHanniMod.feature.storage.reminders
    private val config get() = SkyHanniMod.feature.misc.reminders

    private val reminderTask = ScheduledTask("user reminders") { sendDueReminders() }

    private fun scheduleNextReminder() {
        val nextReminder = storage.values.minOfOrNull { maxOf(it.remindAt, it.lastReminder + config.interval.get().minutes) }
        if (nextReminder == null) reminderTask.cancel() else reminderTask.schedule(nextReminder)
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.interval.onToggle(::scheduleNextReminder)
        scheduleNextReminder()
    }

    private fun getSortedReminders() = storage.entries.sortedBy { it.value.remindAt }

    private fun sendMessage(message: String) = TextHelper.join("§e[Reminder]", " ", message).send(REMINDERS_ACTION_ID)

    private fun parseDuration(text: String): Duration? = try {
        val duration = TimeUtils.getDuration(text)
        if (duration <= 1.seconds) null else duration
    } catch (e: Exception) {
        null
    }

    private fun listReminders(page: Int = 1) {
        TextHelper.displayPaginatedList(
            "SkyHanni Reminders",
            getSortedReminders(),
            chatLineId = REMINDERS_LIST_ID,
            emptyMessage = "No reminders found.",
            currentPage = page,
            maxPerPage = REMINDERS_PER_PAGE,
        ) { reminderEntry ->
            val id = reminderEntry.key
            val reminder = reminderEntry.value
            TextHelper.join(
                "§c✕".asComponent {
                    hover = "§7Click to remove".asComponent()
                    command = "/shremind remove -l $id"
                }.wrap("§8[", "§8]"),
                " ",
                "§e✎".asComponent {
                    hover = "§7Click to start editing".asComponent()
                    suggest = "/shremind edit -l $id ${reminder.reason} "
                }.wrap("§8[", "§8]"),
                " ",
                "§6${reminder.formatShort()}".asComponent {
                    hover = "§7${reminder.formatFull()}".asComponent()
                }.wrap("§8[", "§8]"),
                " ",
                "§7${reminder.reason}",
            )
        }
    }

    private fun createReminder(time: Duration, reminder: String) {
        val remindAt = SimpleTimeMark.now().plus(time)

        storage[StringUtils.generateRandomId()] = Reminder(reminder, remindAt)
        scheduleNextReminder()
        sendMessage("§6Reminder set for ${time.format()}")
    }

    private fun actionReminder(
        args: List<String>,
        command: String,
        vararg arguments: String,
        action: (List<String>, Reminder) -> String,
    ) {
        val argumentText = arguments.joinToString(" ")
        if (args.size < arguments.size) return ChatUtils.userError("/shremind $command $argumentText")

        if (args.first() == "-l") {
            if (args.size < arguments.size + 1) return ChatUtils.userError("/shremind $command -l $argumentText")
            if (storage[args.drop(1).first()] == null) return ChatUtils.userError("Reminder not found!")
            action(args.drop(2), storage[args.drop(1).first()]!!).apply {
                listReminders(1)
                sendMessage(this)
            }
        } else if (storage[args.first()] == null) {
            return ChatUtils.userError("Reminder not found!")
        } else {
            sendMessage(action(args.drop(1), storage[args.first()]!!))
        }
    }

    private fun removeReminder(args: List<String>) = actionReminder(
        args,
        "remove",
        "[id]",
    ) { _, reminder ->
        storage.values.remove(reminder)
        scheduleNextReminder()
        "§cReminder deleted."
    }

    private fun editReminder(args: List<String>) = actionReminder(
        args,
        "edit",
        "[id]",
        "[reminder]",
    ) { arguments, reminder ->
        reminder.reason = arguments.joinToString(" ")
        "§6Reminder edited."
    }

    private fun moveReminder(args: List<String>) = actionReminder(
        args,
        "move",
        "[id]",
        "[time]",
    ) { arguments, reminder ->
        val time = parseDuration(arguments.first()) ?: return@actionReminder "§cInvalid time format!"
        reminder.remindAt = SimpleTimeMark.now().plus(time)
        reminder.lastReminder = SimpleTimeMark.farPast()
        scheduleNextReminder()
        "§6Reminder moved to ${time.format()}"
    }

    private fun help() {
        TextHelper.createDivider().send()
        "§6SkyHanni Reminder Commands:".asComponent().send()
        "§e/shremind <time> <reminder> - §bCreates a new reminder".asComponent().send()
        "§e/shremind list <page> - §bLists all reminders".asComponent().send()
        "§e/shremind remove <id> - §bRemoves a reminder".asComponent().send()
        "§e/shremind edit <id> <reminder> - §bEdits a reminder".asComponent().send()
        "§e/shremind move <id> <time> - §bMoves a reminder".asComponent().send()
        "§e/shremind help - §bShows this help message".asComponent().send()
        TextHelper.createDivider().send()
    }

    private fun sendDueReminders() {
        if (!SkyBlockUtils.onHypixel) return
        val remindersToSend = mutableListOf<Component>()
        val firedReasons = mutableListOf<String>()

        for ([id, reminder] in getSortedReminders()) {
            if (!reminder.shouldRemind(config.interval.get().minutes)) continue
            reminder.lastReminder = SimpleTimeMark.now()
            firedReasons.add(reminder.reason)
            var actionsComponent: Component? = null

            if (!config.autoDeleteReminders) {
                actionsComponent = TextHelper.join(
                    " ",
                    "§a✔".asComponent {
                        hover = "§7Click to dismiss".asComponent()
                        command = "/shremind remove $id"
                    }.wrap("§8[", "§8]"),
                    " ",
                    "§e§l⟳".asComponent {
                        hover = "§7Click to move".asComponent()
                        suggest = "/shremind move $id 1m"
                    }.wrap("§8[", "§8]"),
                )
            } else {
                storage.remove(id)
            }

            remindersToSend.add(
                TextHelper.join(
                    "§e[Reminder]".asComponent {
                        hover = "§7Reminders by SkyHanni".asComponent()
                    },
                    actionsComponent,
                    " ",
                    "§6${reminder.reason}",
                ),
            )
        }

        if (remindersToSend.isNotEmpty()) {
            SoundUtils.repeatSound(150, 3, SoundUtils.createSound("block.note_block.pling", 1.5f, isWarning = true))
            if (config.showTitle) {
                val subtitle = if (firedReasons.size == 1) "§e${firedReasons.first()}" else null
                val titleText = if (firedReasons.size == 1) "§cReminder!" else "§c${firedReasons.size} Reminders!"
                TitleManager.sendTitle(titleText, subtitleText = subtitle, duration = 3.seconds)
            }
            val id = if (config.autoDeleteReminders) 0 else REMINDERS_MESSAGE_ID
            TextHelper.join(remindersToSend, separator = TextHelper.NEWLINE).send(id)
        }
        scheduleNextReminder()
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shremind") {
            description = "Set a reminder for yourself"
            literal("list") {
                argCallback("page", BrigadierArguments.integer()) { page ->
                    listReminders(page)
                }
                simpleCallback {
                    listReminders()
                }
            }
            literal("remove", "delete") {
                argCallback("reminder", BrigadierArguments.greedyString()) {
                    removeReminder(it.split(" "))
                }
            }
            literal("edit", "update") {
                argCallback("reminder", BrigadierArguments.greedyString()) {
                    editReminder(it.split(" "))
                }
            }
            literal("move") {
                argCallback("reminder", BrigadierArguments.greedyString()) {
                    moveReminder(it.split(" "))
                }
            }
            literalCallback("help") {
                help()
            }
            arg("time", BrigadierArguments.string()) { time ->
                argCallback("name", BrigadierArguments.greedyString()) { name ->
                    val parsedTime = parseDuration(getArg(time))
                    if (parsedTime == null) {
                        ChatUtils.userError("Invalid time format")
                        return@argCallback
                    }
                    createReminder(parsedTime, name)
                }
                simpleCallback {
                    help()
                }
            }
            simpleCallback {
                help()
            }
        }
    }
}
