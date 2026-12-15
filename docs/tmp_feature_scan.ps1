$root = "I:\MINECRAFT_MODS\Shaders_examples"
$out  = "I:\MINECRAFT_MODS\Oculus-1.12_\docs\tmp_feature_scan.txt"

$featureTokens = [ordered]@{
  mc_Entity        = 'mc_Entity'
  mc_midTexCoord   = 'mc_midTexCoord'
  at_tangent       = 'at_tangent'
  at_midBlock      = 'at_midBlock'
  mc_chunkFade     = 'mc_chunkFade'
  centerDepth      = 'centerDepthSmooth'
  depthtex0        = 'depthtex0'
  depthtex1        = 'depthtex1'
  depthtex2        = 'depthtex2'
  shadowcolor0     = 'shadowcolor0'
  shadowcolor1     = 'shadowcolor1'
  shadowcomp       = 'shadowcomp'
  noisetex         = 'noisetex'
  gaux1            = 'gaux1'
  gaux4            = 'gaux4'
  gcolor           = 'gcolor'
  gdepth           = 'gdepth'
  gnormal          = 'gnormal'
  composite_legacy = '\bcomposite\b'
  iris_FragData    = 'iris_FragData'
  renderStage      = 'renderStage'
  entityId         = 'entityId'
  blockEntityId    = 'blockEntityId'
  heldItemId       = 'heldItemId'
  itemId           = 'itemId'
  entityColor      = 'entityColor'
  blockEntity      = 'blockEntityId'
  currentColorSpace= 'currentColorSpace'
  alphaTestRef     = 'alphaTestRef'
  wetness          = 'wetness'
  eyeBrightness    = 'eyeBrightnessSmooth'
  screenBrightness = 'screenBrightness'
  atlasSize        = 'atlasSize'
  cloudTime        = 'cloudTime'
}

$progIds = @(
 'prepare','deferred','composite','final','shadow','shadowcomp','begin','end',
 'gbuffers_basic','gbuffers_line','gbuffers_textured','gbuffers_textured_lit',
 'gbuffers_skybasic','gbuffers_skytextured','gbuffers_clouds','gbuffers_terrain',
 'gbuffers_terrain_sodium','gbuffers_water','gbuffers_water_sodium','gbuffers_block',
 'gbuffers_block_translucent','gbuffers_beaconbeam','gbuffers_entities',
 'gbuffers_entities_glowing','gbuffers_entities_translucent','gbuffers_spidereyes',
 'gbuffers_armor_glint','gbuffers_hand','gbuffers_hand_water','gbuffers_weather',
 'gbuffers_damagedblock','shadow_sodium','dh_terrain','dh_water',
 'clrwl_gbuffers','clrwl_shadow','voxy_opaque','voxy_translucent'
)

$sb = New-Object System.Text.StringBuilder

foreach ($pack in Get-ChildItem $root -Directory) {
  $sh = Join-Path $pack.FullName 'shaders'
  if (-not (Test-Path $sh)) { $sh = $pack.FullName }

  $files = Get-ChildItem $sh -Recurse -File -ErrorAction SilentlyContinue
  $glsl  = $files | Where-Object { $_.Extension -in '.vsh','.fsh','.gsh','.csh','.tcs','.tes','.glsl','.inc' }
  $propsFiles = $files | Where-Object { $_.Extension -eq '.properties' }

  $text = ''
  foreach ($f in $glsl) { $text += "`n" + (Get-Content $f.FullName -Raw -ErrorAction SilentlyContinue) }
  $ptext = ''
  foreach ($f in $propsFiles) { $ptext += "`n" + (Get-Content $f.FullName -Raw -ErrorAction SilentlyContinue) }

  [void]$sb.AppendLine("======================================================================")
  [void]$sb.AppendLine("PACK: " + $pack.Name)

  $present = @()
  foreach ($id in $progIds) {
    $hit = $files | Where-Object { $_.BaseName -eq $id } | Select-Object -First 1
    if ($hit) { $present += $id }
  }
  [void]$sb.AppendLine("programs: " + ($present -join ','))

  $geom = $glsl | Where-Object { $_.Extension -in '.gsh','.tcs','.tes' } | ForEach-Object { $_.Extension }
  [void]$sb.AppendLine("geometry/tess: " + (($geom | Sort-Object -Unique) -join ','))

  # --- shaders.properties directives -------------------------------------
  $lines = ($ptext -split "`r?`n") | Where-Object { $_ -match '\S' -and $_ -notmatch '^\s*#' }

  $uni = $lines | Where-Object { $_ -match '^\s*uniform\.' }
  $img = $lines | Where-Object { $_ -match '^\s*image\.' }
  $buf = $lines | Where-Object { $_ -match '^\s*buffer\.' }
  [void]$sb.AppendLine("directives: uniform.*=" + $uni.Count + " image.*=" + $img.Count + " buffer.*=" + $buf.Count)

  $flags = @()
  $flags += ($lines | Where-Object { $_ -match '^\s*iris\.features\.(required|optional)' })
  if ($flags) { [void]$sb.AppendLine("features:"); foreach ($l in $flags) { [void]$sb.AppendLine('  ' + $l.Trim()) } }

  $misc = $lines | Where-Object { $_ -match '^\s*(renderScale|shadowMapResolution|shadowDistance|shadowTerrain|shadowEntities|shadowBlockEntities|shadowPlayer|shadowcolor|clouds|oldLighting|separateAo|vignette|underwaterOverlay|particles\.|sun|moon|size\.|scale\.|alphaTest|noiseTexture|allowConcurrentCompute|supportsColorSpaceConversion|maxShadowDistance|shadowCulling|shadowHardwareFiltering)' }
  if ($misc) { [void]$sb.AppendLine("settings: "); foreach ($l in $misc) { [void]$sb.AppendLine('  ' + $l.Trim()) } }

  $perBufferBlend = $lines | Where-Object { $_ -match '^\s*blend\.[A-Za-z0-9_]+\.(colortex|gcolor|gdepth|gnormal|gaux|composite)' }
  [void]$sb.AppendLine("perBufferBlend: " + $perBufferBlend.Count)

  $texDirectives = $lines | Where-Object { $_ -match '^\s*texture\.' }
  [void]$sb.AppendLine("texture.*: " + $texDirectives.Count)

  $programGates = $lines | Where-Object { $_ -match '^\s*program\.' }
  [void]$sb.AppendLine("program.*: " + $programGates.Count)

  # --- GLSL feature usage ------------------------------------------------
  $counts = @()
  foreach ($k in $featureTokens.Keys) {
    $n = [regex]::Matches($text, $featureTokens[$k]).Count
    if ($n -gt 0) { $counts += ($k + '=' + $n) }
  }
  [void]$sb.AppendLine("glsl: " + ($counts -join ' '))

  $ssbo = [regex]::Matches($text,'layout\s*\(\s*std430').Count
  $imageStore = [regex]::Matches($text,'imageStore\s*\(').Count
  $imageLoad = [regex]::Matches($text,'imageLoad\s*\(').Count
  $compute = [regex]::Matches($text,'local_size').Count
  [void]$sb.AppendLine("advanced: std430=" + $ssbo + " imageStore=" + $imageStore + " imageLoad=" + $imageLoad + " compute=" + $compute)

  # material maps
  $mat = @()
  foreach ($m in @('block.properties','item.properties','entity.properties')) {
    if (Test-Path (Join-Path $sh $m)) { $mat += $m }
  }
  [void]$sb.AppendLine("materialMaps: " + ($mat -join ','))
}

Set-Content -Path $out -Value $sb.ToString() -Encoding UTF8
Write-Output ("written " + $out + " (" + (Get-Item $out).Length + " bytes)")
