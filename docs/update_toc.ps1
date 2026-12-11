param(
    [Parameter(Mandatory = $true)][string]$Docx,
    [Parameter(Mandatory = $true)][string]$Pdf
)

$ErrorActionPreference = 'Stop'
$word = New-Object -ComObject Word.Application
$word.Visible = $false
$word.DisplayAlerts = 0
$doc = $null
try {
    $doc = $word.Documents.Open($Docx, $false, $false)
    $doc.Fields.Update() | Out-Null
    for ($i = 1; $i -le $doc.TablesOfContents.Count; $i++) {
        $doc.TablesOfContents.Item($i).Update()
    }
    $doc.Repaginate()
    $doc.Save()
    $doc.ExportAsFixedFormat($Pdf, 17) | Out-Null
    Write-Output ("toc={0} pages={1}" -f $doc.TablesOfContents.Count, $doc.ComputeStatistics(2))
}
finally {
    if ($doc -ne $null) { $doc.Close(0) }
    $word.Quit()
}
