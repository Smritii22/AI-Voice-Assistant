# Java Voice AI Assistant

Desktop chat assistant built with Java 21 and JavaFX. Chat window with async send, loading, cancel, retry and error states.
It talks to a **mock AI** by default, or to a real model through **Groq** (free tier) once you add a key.
Voice input (push-to-talk with an editable transcript) and spoken answers (Windows voices) are included. Saved history comes in a later phase.

## Use a real AI (Groq, free tier)

1. Create a free key at https://console.groq.com/keys (no credit card needed).
2. In the project folder (next to `pom.xml`), copy `.env.example` to a new file named `.env`
   and replace `your-key-here` with your key. Create it in VS Code or Notepad.
3. Run the app. The header should say `Connected to Groq · <model>`.

Without a key the header says "Mock AI mode" and the app still works.
`.env` is git-ignored. Never commit it, never paste the key into chat or screenshots.
If a key leaks, delete it on the Groq console and create a new one.
The free tier has rate limits, so a "rate limit reached" message just means wait a minute.
Groq retires models regularly (llama-3.3-70b-versatile was shut down on 16 Aug 2026). If you see "does not accept this model name", pick a current one from https://console.groq.com/docs/models and set `GROQ_MODEL` in `.env`, no rebuild needed.

## Setup (Windows 11 + VS Code)

1. Install a **JDK 21** (for example Eclipse Temurin 21) and check it:
   ```
   java -version
   echo %JAVA_HOME%
   ```
2. Install **Apache Maven** once, then generate the Maven Wrapper inside this folder:
   ```
   mvn -N wrapper:wrapper
   ```
   After that you can use `mvnw` / `mvnw.cmd` and no longer need a global Maven.
3. Install the VS Code **Extension Pack for Java**, then open this folder.

## Run

```
mvnw javafx:run
```

or open `Launcher.java` in VS Code and click **Run**.

## Voice input

1. Press **Speak**, talk, then press **Stop**. The microphone is only on in between (maximum 60 seconds).
2. The transcript appears in the input box. Correct it if needed, then press **Send**. It is never sent automatically.
3. **Cancel** discards a recording or stops a transcription.

With a Groq key, the recording is sent to Groq's Whisper model to be transcribed. Without a key, a mock transcript is
used and nothing leaves your computer. Set `STT_LANGUAGE` in `.env` (for example `hi` or `en`) if automatic language detection guesses wrong.

**If you see "No sound was detected":** open Windows **Settings > Privacy & security > Microphone** and make sure
*Microphone access* and *Let desktop apps access your microphone* are on. Also check that the right input device is the Windows default.

## Spoken answers

- Press **Speak** under any answer to hear it, and **Stop** to silence it.
- Tick **Read answers aloud** to hear every new answer automatically (off by default).
- Sending a message or pressing the microphone silences the assistant first.
- Uses the voices built into Windows, so it needs no key and works offline. Markdown symbols and code blocks are not read out.
- Optional `.env` settings: `TTS_VOICE` (an installed voice name) and `TTS_RATE` (-10 slow to 10 fast).
  List installed voices in PowerShell:
  `Add-Type -AssemblyName System.Speech; (New-Object System.Speech.Synthesis.SpeechSynthesizer).GetInstalledVoices() | % { $_.VoiceInfo.Name }`

## Test

```
mvnw test
```

## Try it

| Type this        | What happens                                  |
|------------------|-----------------------------------------------|
| any text         | mock AI echoes it back after ~0.8 s           |
| `/fail ...`      | provider error, shows the Retry button        |
| `/slow ...`      | mock waits 60 s, press Cancel or wait for the 30 s timeout |

Enter sends, Shift+Enter adds a new line, right-click a bubble to copy.

## Structure

```
app/          Launcher, MainApp (wires everything together)
domain/       Message, Conversation, Role, MessageStatus
service/      ChatService, VoiceInputService, SpeechOutputService, SpeechText, ChatOptions, SendResult   (no JavaFX in here)
provider/llm/ LlmClient interface, GroqLlmClient, MockLlmClient, LlmException
audio/        AudioRecorder, JavaSoundRecorder (microphone), PcmAudio, RecordedAudio
provider/stt/ SpeechToTextService, GroqSpeechToTextService, MockSpeechToTextService
provider/tts/ TextToSpeechService, WindowsSpeechService, VoiceOptions
config/       AppConfig (reads GROQ_API_KEY from environment or .env)
persistence/  ConversationRepository, InMemoryConversationRepository
ui/           ChatView (layout), ChatViewModel (logic), ChatState
```

