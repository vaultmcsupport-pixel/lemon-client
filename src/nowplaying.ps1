# Prints the song Windows is playing (Spotify, a browser, any app using the media controls)
# as one JSON line per second. Read by src/lyrics.js. Nothing leaves the computer here.
$ErrorActionPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
  $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, [Type]$type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $null = $t.Wait(-1); $t.Result }
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$propsType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]
$streamType = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$coverKey = ''
$asStream = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [Type[]]@([Windows.Storage.Streams.IInputStream]))
# The cover as a 96px square PNG, sent once per song (Minecraft can only read PNG).
function Cover($p) {
  try {
    $ras = Await ($p.Thumbnail.OpenReadAsync()) $streamType
    # PowerShell cannot cast the WinRT stream itself; reflection lets .NET do the conversion.
    $st = $asStream.Invoke($null, @($ras))
    $ms = New-Object IO.MemoryStream; $st.CopyTo($ms); $st.Dispose(); $ms.Position = 0
    $img = [System.Drawing.Image]::FromStream($ms)
    $side = [Math]::Min($img.Width, $img.Height)
    $bmp = New-Object System.Drawing.Bitmap 96, 96
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.DrawImage($img, (New-Object System.Drawing.Rectangle 0, 0, 96, 96), (New-Object System.Drawing.Rectangle ([int](($img.Width - $side) / 2)), ([int](($img.Height - $side) / 2)), $side, $side), [System.Drawing.GraphicsUnit]::Pixel)
    $out = New-Object IO.MemoryStream; $bmp.Save($out, [System.Drawing.Imaging.ImageFormat]::Png)
    $g.Dispose(); $bmp.Dispose(); $img.Dispose()
    return [Convert]::ToBase64String($out.ToArray())
  } catch { return $null }
}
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
      $cover = $null
      $k = "$($p.Title)|$($p.Artist)"
      if ($k -ne $coverKey -and $p.Thumbnail) { $cover = Cover $p; if ($cover) { $coverKey = $k } }
      $out = [pscustomobject]@{
        app = $s.SourceAppUserModelId; title = $p.Title; artist = $p.Artist; album = $p.AlbumTitle
        pos = [long]$tl.Position.TotalMilliseconds; dur = [long]$tl.EndTime.TotalMilliseconds
        upd = $tl.LastUpdatedTime.ToUnixTimeMilliseconds()
        now = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
        playing = ($s.GetPlaybackInfo().PlaybackStatus -eq 'Playing'); cover = $cover
      } | ConvertTo-Json -Compress
    }
  } catch {}
  [Console]::Out.WriteLine($out)
  [Console]::Out.Flush()
  # Wait a second, but answer play, pause, next and previous from the game straight away.
  for ($i = 0; $i -lt 10; $i++) {
    $cmdFile = $env:LEMON_MEDIA_CMD
    if ($cmdFile -and (Test-Path -LiteralPath $cmdFile)) {
      $cmd = ''
      try { $cmd = (Get-Content -LiteralPath $cmdFile -Raw).Trim(); Remove-Item -LiteralPath $cmdFile -Force } catch {}
      try {
        if ($s) {
          switch ($cmd) {
            'toggle' { $null = $s.TryTogglePlayPauseAsync() }
            'next' { $null = $s.TrySkipNextAsync() }
            'prev' { $null = $s.TrySkipPreviousAsync() }
          }
        }
      } catch {}
      if ($cmd) { break }
    }
    Start-Sleep -Milliseconds 100
  }
}
