param(
    [Parameter(Mandatory)]
    [string] $Espeak
)

$ErrorActionPreference = 'Stop'
$Espeak = (Resolve-Path -LiteralPath $Espeak).Path
$env:ESPEAK_DATA_PATH = Split-Path -Parent $Espeak
$assets = Join-Path $PSScriptRoot '../app/src/main/assets'
$voice = Join-Path $assets 'voice'
New-Item -ItemType Directory -Path $voice -Force | Out-Null
$inputFile = Join-Path ([System.IO.Path]::GetTempPath()) ("okuma-" + [guid]::NewGuid() + ".txt")

function Write-Clip([string] $Id, [string] $Text) {
    $output = Join-Path $voice "$Id.wav"
    [System.IO.File]::WriteAllText($inputFile, $Text, [System.Text.UTF8Encoding]::new($false))
    & $Espeak -v tr -b 1 -s 135 -p 48 -w $output -f $inputFile
    if ($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath $output)) {
        throw "Ses olusturulamadi: $Id"
    }
}

# eSpeak NG phoneme notation. Use contextual words for sounds the engine
# does not render reliably in isolation.
$sounds = @("'E", 'l', "'a", 'k', "'i", 'n', "'O", 'm', "'u", 't', "'y", 'j',
    "'W", 'R', "'@", '', 's', '', 'z', 'tS', '', 'S', '', 'p', 'h', 'v', '', 'f', 'Z')

try {
    foreach ($line in Get-Content -Encoding UTF8 -LiteralPath (Join-Path $assets 'prompts.tsv')) {
        $id, $text = $line.Split("`t", 2)
        Write-Clip $id $text
    }
    $lessons = Get-Content -Encoding UTF8 -LiteralPath (Join-Path $assets 'lessons.tsv')
    $syllables = Get-Content -Encoding UTF8 -LiteralPath (Join-Path $assets 'syllables.txt')
    for ($index = 0; $index -lt $lessons.Count; $index++) {
        $fields = $lessons[$index].Split("`t")
        if ($fields[0]) {
            $sound = $sounds[$index]
            $sample = if ($sound) { "[[$sound]]" } else { $fields[3] }
            Write-Clip "${index}_sound" $sample
            Write-Clip "${index}_name" $fields[2]
        }
        Write-Clip "${index}_word" $fields[3]
        if ($fields[7]) { Write-Clip "${index}_sentence" $fields[7] }
        $parts = $syllables[$index].Split(' ')
        if ($parts.Count -gt 1) {
            for ($part = 0; $part -lt $parts.Count; $part++) {
                Write-Clip "${index}_syllable_$part" $parts[$part]
            }
        }
    }
    Get-ChildItem -LiteralPath $voice -Filter '*.wav' | Measure-Object -Property Length -Sum
} finally {
    if (Test-Path -LiteralPath $inputFile) { Remove-Item -LiteralPath $inputFile }
}
