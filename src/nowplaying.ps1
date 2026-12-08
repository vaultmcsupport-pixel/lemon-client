# Prints the song Windows is playing (Spotify, a browser, any app using the media controls)
# as one JSON line per second. Read by src/lyrics.js. Nothing leaves the computer here.
$ErrorActionPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
  $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, [Type]$type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $null = $t.Wait(-1); $t.Result }
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$propsType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]
while ($true) {
  $out = '{}'
  try {
    # Prefer a session that is playing; Spotify first when several are.
    $all = @($mgr.GetSessions())
    $playing = @($all | Where-Object { $_.GetPlaybackInfo().PlaybackStatus -eq 'Playing' })
    $s = ($playing | Where-Object { $_.SourceAppUserModelId -match 'Spotify' } | Select-Object -First 1)
    if (-not $s) { $s = $playing | Select-Object -First 1 }
    if (-not $s) { $s = $mgr.GetCurrentSession() }
    if ($s) {
      $p = Await ($s.TryGetMediaPropertiesAsync()) $propsType
      $tl = $s.GetTimelineProperties()
      $out = [pscustomobject]@{
        app = $s.SourceAppUserModelId; title = $p.Title; artist = $p.Artist; album = $p.AlbumTitle
        pos = [long]$tl.Position.TotalMilliseconds; dur = [long]$tl.EndTime.TotalMilliseconds
        upd = $tl.LastUpdatedTime.ToUnixTimeMilliseconds()
        now = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
        playing = ($s.GetPlaybackInfo().PlaybackStatus -eq 'Playing')
      } | ConvertTo-Json -Compress
    }
  } catch {}
  [Console]::Out.WriteLine($out)
  [Console]::Out.Flush()
  Start-Sleep -Milliseconds 1000
}
