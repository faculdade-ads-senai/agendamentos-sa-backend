# Agenda SA - sistema rodando no seu PC com os dados de demonstracao, em um comando (Windows).
#
# Sobe um PostgreSQL proprio (portatil, nao instala nada no Windows), o backend com o perfil dev
# e, se achar a pasta frontend-agendamento ao lado do backend, o painel.
#
#   powershell -ExecutionPolicy Bypass -File scripts\demo-local.ps1          sobe tudo
#   powershell -ExecutionPolicy Bypass -File scripts\demo-local.ps1 -Parar   para tudo
#
# Painel: http://localhost:5173   API: http://localhost:8080
# Login exclusivo Google: configure GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET e MASTER_EMAIL antes de executar.
#
# Na primeira vez baixa o PostgreSQL (cerca de 390 MB) para %LOCALAPPDATA%\agenda-sa-postgres.
# Ele usa a porta 5433, para nao bater com um PostgreSQL que voce ja tenha na 5432, e so aceita
# conexao do proprio PC (usuario postgres, senha postgres). Seu banco de sempre nao e tocado.
# Para apagar tudo: rode com -Parar e apague a pasta acima.
# Requisitos: Java 21 ou mais novo; Node.js so para o painel.
#
# Opcoes: -Painel <pasta do frontend>, -Porta <porta do PostgreSQL>, -Pasta <pasta do PostgreSQL>,
#         -SemJanela (sem janelas; os logs ficam na pasta do PostgreSQL).

param(
    [switch]$Parar,
    [switch]$SemJanela,
    [int]$Porta = 5433,
    [string]$Pasta = "$env:LOCALAPPDATA\agenda-sa-postgres",
    [string]$Painel = (Join-Path $PSScriptRoot '..\..\frontend-agendamento')
)

$versao  = '18.7-1'
$backend = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
New-Item -ItemType Directory -Force $Pasta | Out-Null
$base    = (New-Object -ComObject Scripting.FileSystemObject).GetFolder($Pasta).ShortPath  # sem acento
$bin     = "$base\pgsql\bin"
$dados   = "$base\dados"
$pids    = "$base\processos.txt"
$env:PGPASSWORD = 'postgres'

function Parar-Apps {
    if (Test-Path $pids) {
        foreach ($id in Get-Content $pids) { if ($id) { & taskkill.exe /PID $id /T /F 2>&1 | Out-Null } }
        Remove-Item $pids
    }
}
function Banco-No-Ar {
    if (-not (Test-Path "$bin\pg_isready.exe")) { return $false }
    & "$bin\pg_isready.exe" -h localhost -p $Porta -q
    return ($LASTEXITCODE -eq 0)
}

if ($Parar) {
    Parar-Apps
    if (Banco-No-Ar) { & "$bin\pg_ctl.exe" -D $dados -m fast -w stop | Out-Null }
    'Parado.'
    return
}
Parar-Apps   # se ficou algo de uma rodada anterior

# 1. Java 21 ou mais novo
$javaExe = if ($env:JAVA_HOME) { "$env:JAVA_HOME\bin\java.exe" } else { (Get-Command java -ErrorAction SilentlyContinue).Source }
if (-not $javaExe -or -not (Test-Path $javaExe)) { 'Java nao encontrado. Instale o JDK 21 ou mais novo.'; return }
$props  = (& $javaExe -XshowSettings:properties -version 2>&1) | ForEach-Object { "$_" } | Out-String
$versaoJava = [int][regex]::Match($props, 'java\.specification\.version = (\d+)').Groups[1].Value
if ($versaoJava -lt 21) { "Java $versaoJava encontrado; o backend precisa do 21 ou mais novo."; return }
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = [regex]::Match($props, 'java\.home = (.+)').Groups[1].Value.Trim() }

# 2. PostgreSQL portatil
if (-not (Test-Path "$bin\postgres.exe")) {
    $zip = "$base\postgresql.zip"
    "Baixando o PostgreSQL $versao (cerca de 390 MB, so na primeira vez)..."
    & curl.exe -L --fail -o $zip "https://get.enterprisedb.com/postgresql/postgresql-$versao-windows-x64-binaries.zip"
    if ($LASTEXITCODE -ne 0) { 'Falha no download do PostgreSQL.'; return }
    'Extraindo...'
    & "$env:SystemRoot\System32\tar.exe" -xf $zip -C $base pgsql/bin pgsql/lib pgsql/share
    Remove-Item $zip
    if (-not (Test-Path "$bin\postgres.exe")) { 'Falha ao extrair o PostgreSQL.'; return }
}
if (-not (Test-Path "$dados\PG_VERSION")) {
    'Criando o banco local...'
    Set-Content "$base\senha.txt" 'postgres' -Encoding ascii -NoNewline
    & "$bin\initdb.exe" -D $dados -U postgres --pwfile="$base\senha.txt" -A scram-sha-256 -E UTF8 --no-locale *> "$base\initdb.log"
    Remove-Item "$base\senha.txt"
    if (-not (Test-Path "$dados\PG_VERSION")) { "Falha ao criar o banco. Veja $base\initdb.log"; return }
}
if (-not (Banco-No-Ar)) {
    Start-Process -FilePath "$bin\pg_ctl.exe" -WindowStyle Hidden -ArgumentList @(
        '-D', $dados, '-l', "$base\postgres.log", '-o', "`"-p $Porta -c listen_addresses=localhost`"", 'start')
    foreach ($i in 1..30) { if (Banco-No-Ar) { break }; Start-Sleep -Seconds 1 }
}
if (-not (Banco-No-Ar)) { "O PostgreSQL nao subiu. Veja $base\postgres.log"; return }
$existe = & "$bin\psql.exe" -h localhost -p $Porta -U postgres -X -A -t -c "SELECT 1 FROM pg_database WHERE datname = 'agenda_sa_demo'"
if (-not $existe) { & "$bin\psql.exe" -h localhost -p $Porta -U postgres -X -q -c 'CREATE DATABASE agenda_sa_demo' }
"PostgreSQL pronto na porta $Porta (banco agenda_sa_demo)."

# 3. Backend (perfil dev) e painel
$env:SESSION_COOKIE_SECURE = 'false'
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:DB_HOST = 'localhost'; $env:DB_PORT = "$Porta"; $env:DB_NAME_DEMO = 'agenda_sa_demo'
$env:DB_USERNAME = 'postgres'; $env:DB_PASSWORD = 'postgres'

function Abrir($nome, $comando, $pasta) {
    $op = @{ FilePath = 'cmd.exe'; ArgumentList = "/c title Agenda SA - $nome & $comando"
             WorkingDirectory = $pasta; PassThru = $true }
    if ($SemJanela) {
        $op.WindowStyle = 'Hidden'
        $op.RedirectStandardOutput = "$base\$nome.log"; $op.RedirectStandardError = "$base\$nome-erro.log"
    } else { $op.WindowStyle = 'Minimized' }
    Start-Process @op
}
$processos = @()
$api = Abrir 'backend' '.\mvnw.cmd spring-boot:run' $backend
$processos += $api.Id

$temPainel = Test-Path (Join-Path $Painel 'package.json')
if ($temPainel -and -not (Get-Command npm.cmd -ErrorAction SilentlyContinue)) {
    'Node.js nao encontrado: subindo so o backend.'; $temPainel = $false
}
if ($temPainel) {
    $Painel = (Resolve-Path $Painel).Path
    if (-not (Test-Path "$Painel\node_modules")) {
        'Instalando as dependencias do painel (so na primeira vez)...'
        Push-Location $Painel; & npm.cmd ci --no-audit --no-fund *> "$base\npm-ci.log"; Pop-Location
    }
    $processos += (Abrir 'painel' 'npm.cmd run dev' $Painel).Id
} elseif (-not (Test-Path (Join-Path $Painel 'package.json'))) {
    "Painel nao encontrado em $Painel : subindo so o backend (use -Painel <pasta> para indicar)."
}
$processos | Set-Content $pids

'Subindo o backend (na primeira vez o Maven baixa as dependencias e demora mais)...'
$ok = $false
foreach ($i in 1..150) {
    try { Invoke-WebRequest 'http://localhost:8080/api/v1/auth/me' -UseBasicParsing -TimeoutSec 2 | Out-Null; $ok = $true }
    catch { if ($_.Exception.Response) { $ok = $true } }   # 401 sem login = backend no ar
    if ($ok -or $api.HasExited) { break }
    Start-Sleep -Seconds 2
}
if (-not $ok) { 'O backend nao subiu. Veja a janela "Agenda SA - backend" (ou backend-erro.log com -SemJanela).'; return }
if ($temPainel) { 'Pronto: abra http://localhost:5173' } else { 'Pronto: API em http://localhost:8080' }
'Entre com a conta Google configurada em MASTER_EMAIL.'
'Para parar: rode o mesmo comando com -Parar.'
