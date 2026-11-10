$root = "I:\MINECRAFT_MODS\Shaders_examples"
$out  = "I:\MINECRAFT_MODS\Oculus-1.12_\docs\tmp_shader_audit.txt"

$tokens = [ordered]@{
  ssbo            = '\bbuffer\s+[A-Za-z_]\w*\s*\{'
  imageType       = 'uniform\s+(?:readonly\s+|writeonly\s+|coherent\s+)*(?:i|u)?image'
  imageStore      = 'imageStore\s*\('
  imageLoad       = 'imageLoad\s*\('
  atomic          = 'atomic(?:Add|Max|Min|And|Or|Xor|Exchange|CompSwap)\s*\('
  computeLayout   = 'layout\s*\(\s*local_size'
  workGroupSize   = 'gl_WorkGroupSize'
  texelFetch      = 'texelFetch\s*\('
  textureGather   = 'textureGather\s*\('
  textureSize     = 'textureSize\s*\('
  textureLod      = 'textureLod\s*\('
  textureGrad     = 'textureGrad\s*\('
  sampler2DArray  = 'sampler2DArray'
  sampler3D       = 'sampler3D'
  samplerCube     = 'samplerCube'
  samplerShadow   = 'sampler2DShadow'
  samplerBuffer   = 'samplerBuffer'
  switchStmt      = '\bswitch\s*\('
  include         = '#include'
  glMVP           = 'gl_ModelViewProjectionMatrix'
  glMV            = 'gl_ModelViewMatrix'
  glProj          = 'gl_ProjectionMatrix'
  glNormalMat     = 'gl_NormalMatrix'
  glTexMat        = 'gl_TextureMatrix'
  glMultiTex      = 'gl_MultiTexCoord'
  glColor         = 'gl_Color\b'
  glNormal        = 'gl_Normal\b'
  glVertex        = 'gl_Vertex\b'
  ftransform      = 'ftransform\s*\('
  glFragData      = 'gl_FragData'
  texture2D       = 'texture2D\s*\('
  fogFrag         = 'gl_FogFragCoord'
  frontFacing     = 'gl_FrontFacing'
  clipVertex      = 'gl_ClipVertex'
  lightSource     = 'gl_LightSource'
  secondaryColor  = 'gl_SecondaryColor'
  gbufferPrevious = 'gbufferPrevious'
  shadowProj      = 'shadowProjection'
  shadowMV        = 'shadowModelView'
  cameraPos       = 'cameraPosition'
  relEye          = 'relativeEyePosition'
  sunPos          = 'sunPosition'
  moonPos         = 'moonPosition'
  shadowLightPos  = 'shadowLightPosition'
  entityColor     = 'entityColor'
  entityId        = 'entityId'
  blockEntityId   = 'blockEntityId'
  heldItemId      = 'heldItemId'
  heldBlockLight  = 'heldBlockLightValue'
  itemId          = 'itemId'
  frameCounter    = 'frameCounter'
  frameTime       = 'frameTimeCounter'
  renderStage     = 'renderStage'
  worldTime       = 'worldTime'
  worldDay        = 'worldDay'
  moonPhase       = 'moonPhase'
  timeAngle       = 'timeAngle'
  sunAngle        = 'sunAngle'
  rainFactor      = 'rainFactor'
  isEyeInWater    = 'isEyeInWater'
  eyeBrightness   = 'eyeBrightnessSmooth'
  eyeAltitude     = 'eyeAltitude'
  screenBright    = 'screenBrightness'
  nightVision     = 'nightVision'
  blindness       = 'blindness'
  darknessFactor  = 'darknessFactor'
  colorSpace      = 'currentColorSpace'
  alphaTestRef    = 'alphaTestRef'
  thunder         = 'thunderStrength'
  wetness         = 'wetness'
  biomeCategory   = 'biome_category'
  bedrockLevel    = 'bedrockLevel'
  cloudTime       = 'cloudTime'
  atlasSize       = 'atlasSize'
}

$progIds = @(
 'prepare','deferred','composite','final','shadow','shadowcomp','begin','end',
 'gbuffers_basic','gbuffers_line','gbuffers_textured','gbuffers_textured_lit',
 'gbuffers_skybasic','gbuffers_skytextured','gbuffers_clouds','gbuffers_terrain',
 'gbuffers_terrain_sodium','gbuffers_water','gbuffers_water_sodium','gbuffers_block',
 'gbuffers_beaconbeam','gbuffers_entities','gbuffers_entities_glowing','gbuffers_spidereyes',
 'gbuffers_armor_glint','gbuffers_hand','gbuffers_hand_water','gbuffers_weather',
 'gbuffers_damagedblock','shadow_sodium','dh_terrain','dh_water',
 'clrwl_gbuffers','clrwl_shadow','voxy_opaque','voxy_translucent'
)

$sb = New-Object System.Text.StringBuilder

foreach ($pack in Get-ChildItem $root -Directory) {
  $sh = Join-Path $pack.FullName 'shaders'
  if (-not (Test-Path $sh)) { $sh = $pack.FullName }

  $files = Get-ChildItem $sh -Recurse -File -ErrorAction SilentlyContinue |
    Where-Object { $_.Extension -in '.vsh','.fsh','.gsh','.csh','.glsl','.inc','.properties','.json' }
  $text = ''
  foreach ($f in $files) { $text += "`n" + (Get-Content $f.FullName -Raw -ErrorAction SilentlyContinue) }

  [void]$sb.AppendLine("======================================================================")
  [void]$sb.AppendLine("PACK: " + $pack.Name)
  [void]$sb.AppendLine("root: " + $sh.Replace($root,''))
  [void]$sb.AppendLine("files=" + $files.Count)

  $present = @()
  foreach ($id in $progIds) {
    $hit = $files | Where-Object { $_.BaseName -eq $id } | Select-Object -First 1
    if ($hit) { $present += $id }
  }
  [void]$sb.AppendLine("programs: " + ($present -join ','))

  $vers = [regex]::Matches($text,'#version\s+(\d+)') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
  [void]$sb.AppendLine("version: " + ($vers -join ','))
  $exts = [regex]::Matches($text,'#extension\s+(\w+)') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
  if ($exts) { [void]$sb.AppendLine("extensions: " + ($exts -join ',')) }

  $db = [regex]::Matches($text,'DRAWBUFFERS\s*:\s*([0-9a-fA-F]+)') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
  if ($db) { [void]$sb.AppendLine("drawbuffers: " + ($db -join ' ')) }
  $rt = [regex]::Matches($text,'RENDERTARGETS\s*:\s*([0-9a-fA-F]+)') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique
  if ($rt) { [void]$sb.AppendLine("rendertargets: " + ($rt -join ' ')) }

  $fmt = [regex]::Matches($text,'colortex(\d+)Format\s*=\s*(\w+)') | ForEach-Object { 'c'+$_.Groups[1].Value+'='+$_.Groups[2].Value } | Sort-Object -Unique
  if ($fmt) { [void]$sb.AppendLine("formats: " + ($fmt -join ',')) }
  if ($text -match 'colortex\d+Clear\s*=\s*false') { [void]$sb.AppendLine("colortexClearFalse: yes") }

  $counts = @()
  foreach ($k in $tokens.Keys) {
    $n = [regex]::Matches($text, $tokens[$k]).Count
    if ($n -gt 0) { $counts += ($k + '=' + $n) }
  }
  [void]$sb.AppendLine("tokens: " + ($counts -join ' '))

  $props = Join-Path $sh 'shaders.properties'
  if (Test-Path $props) {
    $pt = Get-Content $props -Raw
    $pl = ($pt -split "`r?`n") | Where-Object { $_ -match '^(blend|alphaTest|flip|size|scale|viewport|mipmap|clear|shadowcolor|shadowcomp|prepare|begin|end|clouds|sun|moon|weather|oldLighting|separateAo|underwaterOverlay|vignette|particles|renderScale|shadowDistance|shadowMapResolution|noiseTextureResolution|noiseTexture|iris\.|supportsColorSpaceConversion|allowConcurrentCompute|sunPathRotation|ambientOcclusionLevel|texture\.|customTexture|skipAllRendering|program\.)' }
    if ($pl) { [void]$sb.AppendLine("props:"); foreach ($l in $pl) { [void]$sb.AppendLine('  ' + $l.Trim()) } }
  } else {
    [void]$sb.AppendLine("props: shaders.properties MISSING")
  }
}

Set-Content -Path $out -Value $sb.ToString() -Encoding UTF8
Write-Output ("written " + $out + " (" + (Get-Item $out).Length + " bytes)")
