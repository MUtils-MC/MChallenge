# M-Timer & Clock
Add a timer to your HUD to stop times or display the current time (ingame or real). You have full controle over your timer with design customization or even automated actions like time stops on certain events (like killing the Ender Dragon) and rules like automaticly set the gamemode to spectator after deaths.

You can also give players the oppertunity to opt in or out to the global timer and let them use their own customized timer, only visible for them!

## Access & customize the Timer
All commands (except config commands) can be used with `/timer` for globale timer or with `/ptimer` for personal timer -> `/timer resume` resumes global timer & `/ptimer pause` pauses your personal timer

| Command | Permission | Short Description |
|:-:|:-:|:-:|
| /timer ... | `mutils.command.timer` | Parent command for global timer |
| /ptimer ... | `mutils.command.ptimer` | Parent command for personal timers |
| ... **resume** | *Parent Permission* | Resumes the timer |
| ... **pause** | *Parent Permission* | Pauses the timer |
| ... **setup** | *Parent Permission* | Modify timer settings & design |
| ... **reset** | *Parent Permission* | Resets the time to zero |
| /timer **language** | `mutils.command.timer-config` | Switch between languages |
| /timer **config** | `mutils.command.timer-config` | Reload/ Reset/ Save your configuration |

![GUI](https://cdn.modrinth.com/data/kTmEpjUi/images/5777c2e9659a02134587145384d4ebac222b1bfd.webp)

## Create & Share Designs
The timer provides a complete design creator inside an easy to use GUI. Custom designs support:
- Separate idle and running state design
- Placeholder for time values to change your syntax
- Separate prefix, suffix and hide rule for every placeholder
- Custom animations like gradients

[Adventure MiniMessage](https://webui.adventure.kyroi.net) styling is supported! All designs are saved in a separate json file.<br>

![Editor GUI](https://cdn.modrinth.com/data/kTmEpjUi/images/9e86846ad61a66c18baf15a9452ae2230a51a6eb.webp)


## Rules & Goals
This timer mod is not just a simple display, you can configure it to a smart assistent for your desire!
- Freeze World & Players on pause
- Spectator rules for death or late joins
- Auto-completion on boss kills or failure on death w/ announcement
- Empty server handling


## Support & FAQ
Check out our official FAQ and tutorials if you need help at [MUtils.de/timer](https://mutils.de/timer).

If you have any problems or unanswered questions join our [Discord](https://dc.mutils.de/) to contact us and share your experience with other users!

## API Usage
MTimer implements a public API that can be used by developers to manipulate or inject into the timer. The API is written in Kotlin like MTimer. The API is located at Maven Central, so no extra repo is needed.

```
dependencies {
    implementation("de.miraculixx:timer-api:1.1.2")
}
```
You only need to access the Manager Object to interact with the API
```
val timerAPI = MTimerAPI.instance

if (timerAPI == null) {
    // MTimer is not loaded or not installed.
    // Remember to add MUtils-Timer as softdepend
    return
}

timerAPI.getTimerStatus() // Current status
timerAPI.onStartLogic { // Add your own logic to the timer
    print("Timer Started")
}
```
