$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot\.."
try{
 $d=Join-Path $PSScriptRoot '..\..\test'
 New-Item -ItemType Directory -Path "$d\classes" -Force | Out-Null
 & javac.exe --release 11 -encoding UTF-8 -cp "$d\json.jar" -d "$d\classes" src\EngineState.java src\ReplyRoute.java src\Deck.java src\SpeechReview.java src\Conversation.java src\WakeReplies.java src\WakeNames.java src\Router.java src\Client.java src\Phrases.java src\IntentWords.java src\Session.java src\SearchText.java src\DockFocus.java src\AgendaWords.java src\DateFilter.java test\Check.java
 if($LASTEXITCODE -ne 0){throw 'Compilation failed'}
 & java.exe -cp "$d\json.jar;$d\classes" io.github.ling.echocheck.Check
 if($LASTEXITCODE -ne 0){throw 'Check failed'}
} finally {Pop-Location}
