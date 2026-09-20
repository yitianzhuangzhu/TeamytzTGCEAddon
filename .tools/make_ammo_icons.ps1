# make_ammo_icons.ps1
# Build 16x16 flat item icons for the HE / APFSDS shells out of the 32x32 UV atlases
# that ship with the Blockbench models (models\ammo\<TYPE>\texture*.png).
#
# Why: the atlases are UV sheets, useless as a flat "item/generated" icon.
# Strategy: paste the model's NORTH (side) faces at their model positions into a
# 1:1 side view, then rotate it 45 degrees and fit it into 16x16.
#
# Usage: pwsh -File .tools\make_ammo_icons.ps1

Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$outItems = Join-Path $root 'TeamytzTGCEAddonP-main\TeamytzTGCEAddon\src\main\resources\assets\tgceaddon\textures\items'
$outEnt = Join-Path $root 'TeamytzTGCEAddonP-main\TeamytzTGCEAddon\src\main\resources\assets\tgceaddon\textures\entities'

# element tables dumped from the .bbmodel files: from x/y/z, to x/y/z, north uv [u1,v1,u2,v2]
$HE = @(
    @{ from = @(3, 0, -1);   to = @(6, 2, 1);     uv = @(2, 8, 5, 10) },
    @{ from = @(6, 0.5, -0.5); to = @(7, 1.5, 0.5); uv = @(7, 11, 8, 12) },
    @{ from = @(-8, 0, -1);  to = @(-7, 2, 1);   uv = @(2, 12, 3, 14) },
    @{ from = @(-7, -0.5, -1.5); to = @(3, 2.5, 1.5); uv = @(3, 3, 13, 6) }
)
$APFSDS = @(
    @{ from = @(-8, 0, -0.5); to = @(5, 1, 0.5);  uv = @(1, 1, 14, 2) },
    @{ from = @(5, 0, 0);    to = @(8, 1, 0);     uv = @(0, 2, 3, 3) },
    @{ from = @(5, 0, 0);    to = @(8, 1, 0);     uv = @(0, 3, 3, 4) },
    @{ from = @(-8, 1, 0.5); to = @(-5, 2, 0.5);  uv = @(0, 4, 3, 5) },
    @{ from = @(-8, 0, -0.5); to = @(-5, 1, -0.5); uv = @(0, 5, 3, 6) },
    @{ from = @(-8, 1, -0.5); to = @(-5, 2, -0.5); uv = @(0, 6, 3, 7) },
    @{ from = @(-8, 0, 0.5); to = @(-5, 1, 0.5);  uv = @(6, 2, 9, 3) }
)

function New-SideView {
    param($atlas, $elems)
    $minX = ($elems | ForEach-Object { $_.from[0] } | Measure-Object -Minimum).Minimum
    $maxX = ($elems | ForEach-Object { $_.to[0] } | Measure-Object -Maximum).Maximum
    $minY = ($elems | ForEach-Object { $_.from[1] } | Measure-Object -Minimum).Minimum
    $maxY = ($elems | ForEach-Object { $_.to[1] } | Measure-Object -Maximum).Maximum
    $w = [int]($maxX - $minX); $h = [int]($maxY - $minY)
    $canvas = New-Object System.Drawing.Bitmap($w, $h)
    $g = [System.Drawing.Graphics]::FromImage($canvas)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    foreach ($e in $elems) {
        $uv = $e.uv
        $srcRect = New-Object System.Drawing.Rectangle([int]$uv[0], [int]$uv[1], [int]($uv[2] - $uv[0]), [int]($uv[3] - $uv[1]))
        $dstX = [int]($e.from[0] - $minX)
        $dstY = [int]($maxY - $e.to[1])
        $dstRect = New-Object System.Drawing.Rectangle($dstX, $dstY, [int]($e.to[0] - $e.from[0]), [int]($e.to[1] - $e.from[1]))
        $g.DrawImage($atlas, $dstRect, $srcRect, [System.Drawing.GraphicsUnit]::Pixel)
    }
    $g.Dispose()
    return $canvas
}

function New-RotatedIcon {
    param($sideView)
    # rotate -45 deg (nose up-right) and fit into 16x16
    $diag = [int][Math]::Ceiling(($sideView.Width + $sideView.Height) * 0.75) + 2
    $tmp = New-Object System.Drawing.Bitmap($diag, $diag)
    $g1 = [System.Drawing.Graphics]::FromImage($tmp)
    $g1.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    $g1.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
    $g1.TranslateTransform($diag / 2.0, $diag / 2.0)
    $g1.RotateTransform(-45)
    $g1.DrawImage($sideView, -$sideView.Width / 2.0, -$sideView.Height / 2.0)
    $g1.Dispose()

    # trim to the drawn content, then scale to fit 16x16 preserving aspect
    $minX = $diag; $minY = $diag; $maxX = -1; $maxY = -1
    for ($y = 0; $y -lt $diag; $y++) {
        for ($x = 0; $x -lt $diag; $x++) {
            if ($tmp.GetPixel($x, $y).A -gt 0) {
                if ($x -lt $minX) { $minX = $x }; if ($x -gt $maxX) { $maxX = $x }
                if ($y -lt $minY) { $minY = $y }; if ($y -gt $maxY) { $maxY = $y }
            }
        }
    }
    if ($maxX -lt 0) { throw 'rotated icon is empty' }
    $cw = $maxX - $minX + 1; $ch = $maxY - $minY + 1
    $scale = [Math]::Min(14.0 / $cw, 14.0 / $ch)
    $dw = [Math]::Max(1, [int][Math]::Round($cw * $scale))
    $dh = [Math]::Max(1, [int][Math]::Round($ch * $scale))

    $icon = New-Object System.Drawing.Bitmap(16, 16)
    $g2 = [System.Drawing.Graphics]::FromImage($icon)
    $g2.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    $g2.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
    $dstX = [int]([Math]::Floor((16 - $dw) / 2.0))
    $dstY = [int]([Math]::Floor((16 - $dh) / 2.0))
    $g2.DrawImage($tmp, (New-Object System.Drawing.Rectangle($dstX, $dstY, $dw, $dh)),
        (New-Object System.Drawing.Rectangle($minX, $minY, $cw, $ch)), [System.Drawing.GraphicsUnit]::Pixel)
    $g2.Dispose()
    $tmp.Dispose()
    return $icon
}

function Show-Ascii {
    param($bmp, $label)
    Write-Output "----- $label (16x16) -----"
    for ($y = 0; $y -lt $bmp.Height; $y++) {
        $line = ''
        for ($x = 0; $x -lt $bmp.Width; $x++) {
            $c = $bmp.GetPixel($x, $y)
            if ($c.A -lt 128) { $line += '.' }
            elseif ($c.R -gt 180 -and $c.G -gt 180 -and $c.B -lt 140) { $line += 'Y' }   # yellow body
            elseif ($c.R -gt 200 -and $c.G -gt 120 -and $c.B -lt 100) { $line += 'O' }   # orange
            elseif ($c.R -lt 130 -and $c.G -lt 130 -and $c.B -lt 130) { $line += 'G' }   # grey steel
            else { $line += '+' }
        }
        Write-Output $line
    }
}

$jobs = @(
    @{ name = 'he_shell';     atlas = (Join-Path $root 'models\ammo\HE\texturehe.png');         elems = $HE },
    @{ name = 'apfsds_shell'; atlas = (Join-Path $root 'models\ammo\APFSDS\textureapfsds.png'); elems = $APFSDS }
)

foreach ($j in $jobs) {
    $atlas = New-Object System.Drawing.Bitmap($j.atlas)
    $side = New-SideView -atlas $atlas -elems $j.elems
    Write-Output "$($j.name): side view $($side.Width)x$($side.Height)"
    $icon = New-RotatedIcon -sideView $side
    Show-Ascii -bmp $icon -label $j.name
    $iconPath = Join-Path $outItems "$($j.name).png"
    $icon.Save($iconPath, [System.Drawing.Imaging.ImageFormat]::Png)
    Write-Output "wrote $iconPath"
    # entity texture: straight copy of the atlas
    $entPath = Join-Path $outEnt "$($j.name).png"
    Copy-Item $j.atlas $entPath -Force
    Write-Output "wrote $entPath"
    $icon.Dispose(); $side.Dispose(); $atlas.Dispose()
}
