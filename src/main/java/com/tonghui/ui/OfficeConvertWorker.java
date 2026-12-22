package com.tonghui.ui;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

final class OfficeConvertWorker {
    private static final Session WORD = new Session("WARM|WORD");
    private static final Session POWERPOINT = new Session("WARM|PPT");

    private static final String SCRIPT = """
            $ErrorActionPreference='Stop'
            $script:wordApp=$null
            $script:wordWps=$false
            $script:pptApp=$null
            $script:pptWps=$false
            function Reply([string]$value) {
                [Console]::Out.WriteLine('@@' + $value + '@@')
                [Console]::Out.Flush()
            }
            function Decode([string]$value) {
                return [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($value))
            }
            function Stop-Word {
                if ($null -ne $script:wordApp) { try { $script:wordApp.Quit() } catch {} }
                $script:wordApp=$null
            }
            function Ensure-Word([bool]$fallbackOnly) {
                if ($null -ne $script:wordApp) { return $true }
                if (-not $fallbackOnly) {
                    try {
                        $script:wordApp=New-Object -ComObject Word.Application
                        $script:wordWps=$false
                        $script:wordApp.Visible=$false
                        $script:wordApp.DisplayAlerts=0
                        try { $script:wordApp.AutomationSecurity=3 } catch {}
                        return $true
                    } catch { Stop-Word }
                }
                try {
                    $script:wordApp=New-Object -ComObject KWPS.Application
                    $script:wordWps=$true
                    $script:wordApp.Visible=$false
                    $script:wordApp.DisplayAlerts=0
                    return $true
                } catch { Stop-Word; return $false }
            }
            function Invoke-WordDocument($source,$output) {
                $doc=$null
                try {
                    $doc=$script:wordApp.Documents.Open($source,$false,$true,$false)
                    $doc.ExportAsFixedFormat($output,17)
                    return (Test-Path -LiteralPath $output)
                } catch { return $false } finally {
                    if ($null -ne $doc) { try { $doc.Close(0) } catch {} }
                }
            }
            function Convert-Word($source,$output) {
                if (-not (Ensure-Word $false)) { return $false }
                if (Invoke-WordDocument $source $output) { return $true }
                $usedWps=$script:wordWps
                Stop-Word
                if ($usedWps) { return $false }
                if (-not (Ensure-Word $true)) { return $false }
                return (Invoke-WordDocument $source $output)
            }
            function Stop-PowerPoint {
                if ($null -ne $script:pptApp) { try { $script:pptApp.Quit() } catch {} }
                $script:pptApp=$null
            }
            function Ensure-PowerPoint([bool]$fallbackOnly) {
                if ($null -ne $script:pptApp) { return $true }
                if (-not $fallbackOnly) {
                    try {
                        $script:pptApp=New-Object -ComObject PowerPoint.Application
                        $script:pptWps=$false
                        try { $script:pptApp.DisplayAlerts=1 } catch {}
                        return $true
                    } catch { Stop-PowerPoint }
                }
                try {
                    $script:pptApp=New-Object -ComObject KWPP.Application
                    $script:pptWps=$true
                    return $true
                } catch { Stop-PowerPoint; return $false }
            }
            function Invoke-PowerPoint($source,$directory) {
                $deck=$null
                try {
                    $deck=$script:pptApp.Presentations.Open($source,-1,0,0)
                    if ($deck.Slides.Count -gt 40) { return 40 }
                    $ratio=$deck.PageSetup.SlideWidth / $deck.PageSetup.SlideHeight
                    $width=[int][Math]::Min(1280.0,720.0*$ratio)
                    $height=[int]($width/$ratio)
                    for ($i=1; $i -le $deck.Slides.Count; $i++) {
                        $path=Join-Path $directory ('{0:D3}.png' -f $i)
                        $deck.Slides.Item($i).Export($path,'PNG',$width,$height)
                    }
                    return 0
                } catch { return -1 } finally {
                    if ($null -ne $deck) { try { $deck.Close() } catch {} }
                }
            }
            function Convert-PowerPoint($source,$directory) {
                if (-not (Ensure-PowerPoint $false)) { return -1 }
                $result=Invoke-PowerPoint $source $directory
                if ($result -eq 0 -or $result -eq 40) { return $result }
                $usedWps=$script:pptWps
                Stop-PowerPoint
                if ($usedWps) { return -1 }
                if (-not (Ensure-PowerPoint $true)) { return -1 }
                return (Invoke-PowerPoint $source $directory)
            }
            while ($true) {
                $line=[Console]::In.ReadLine()
                if ($null -eq $line -or $line -eq 'EXIT') { break }
                try {
                    $parts=$line.Split('|')
                    if ($parts[0] -eq 'WARM') {
                        if ($parts.Length -gt 1 -and $parts[1] -eq 'WORD') {
                            [void](Ensure-Word $false)
                        } elseif ($parts.Length -gt 1 -and $parts[1] -eq 'PPT') {
                            [void](Ensure-PowerPoint $false)
                        } else {
                            [void](Ensure-Word $false)
                            [void](Ensure-PowerPoint $false)
                        }
                        Reply 'OK'
                    } elseif ($parts[0] -eq 'WORD') {
                        $source=Decode $parts[1]
                        $output=Decode $parts[2]
                        if (Convert-Word $source $output) { Reply 'OK' } else { Reply 'ERR' }
                    } elseif ($parts[0] -eq 'PPTX') {
                        $source=Decode $parts[1]
                        $directory=Decode $parts[2]
                        $result=Convert-PowerPoint $source $directory
                        if ($result -eq 0) { Reply 'OK' }
                        elseif ($result -eq 40) { Reply 'LIMIT' }
                        else { Reply 'ERR' }
                    } else {
                        Reply 'ERR'
                    }
                } catch {
                    Reply 'ERR'
                }
            }
            Stop-Word
            Stop-PowerPoint
            """;

    private OfficeConvertWorker() {
    }

    static void warmUp() {
        warm(WORD, "tonghui-word-warmup");
        warm(POWERPOINT, "tonghui-powerpoint-warmup");
    }

    private static void warm(Session session, String name) {
        Thread thread = new Thread(() -> {
            try {
                session.request(session.warmCommand);
            } catch (IOException ignored) {
            }
        }, name);
        thread.setDaemon(true);
        thread.start();
    }

    static void convertWord(File source, File target) throws IOException {
        String response = WORD.request("WORD|" + encode(source.getAbsolutePath())
                + "|" + encode(target.getAbsolutePath()));
        if (!"@@OK@@".equals(response)) {
            throw new IOException("请检查 Word 文件能否用 Word 或 WPS 正常打开");
        }
    }

    static int convertPowerPoint(File source, File directory) throws IOException {
        String response = POWERPOINT.request("PPTX|" + encode(source.getAbsolutePath())
                + "|" + encode(directory.getAbsolutePath()));
        if ("@@OK@@".equals(response)) return 0;
        if ("@@LIMIT@@".equals(response)) return 40;
        if ("@@ERR@@".equals(response)) return -1;
        throw new IOException("请检查文件能否用 PowerPoint 或 WPS 正常打开");
    }

    private static String encode(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static final class Session {
        private final Object lock = new Object();
        private final BlockingQueue<String> responses = new LinkedBlockingQueue<>();
        private final String warmCommand;
        private volatile Process process;
        private volatile BufferedWriter input;
        private boolean shutdownRegistered;

        private Session(String warmCommand) {
            this.warmCommand = warmCommand;
        }

        private String request(String command) throws IOException {
            synchronized (lock) {
                ensureStarted();
                try {
                    input.write(command);
                    input.newLine();
                    input.flush();
                } catch (IOException e) {
                    stop();
                    throw e;
                }
                String response;
                try {
                    response = responses.poll(120, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("转换已取消", e);
                }
                if (response == null) {
                    stop();
                    throw new IOException("Office 转换超时，请分段导入");
                }
                if ("@@DEAD@@".equals(response)) {
                    stop();
                    throw new IOException("Office 转换组件意外退出，请重试");
                }
                return response;
            }
        }

        private void ensureStarted() throws IOException {
            if (process != null && process.isAlive()) return;
            stop();
            String encoded = Base64.getEncoder().encodeToString(
                    SCRIPT.getBytes(StandardCharsets.UTF_16LE));
            Process current = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive",
                    "-Sta", "-EncodedCommand", encoded)
                    .redirectErrorStream(true)
                    .start();
            process = current;
            responses.clear();
            input = new BufferedWriter(new OutputStreamWriter(
                    current.getOutputStream(), StandardCharsets.US_ASCII));
            Thread reader = new Thread(() -> {
                try (BufferedReader output = new BufferedReader(new InputStreamReader(
                        current.getInputStream(), StandardCharsets.US_ASCII))) {
                    String line;
                    while ((line = output.readLine()) != null) {
                        if (line.startsWith("@@") && line.endsWith("@@")) {
                            responses.offer(line);
                        }
                    }
                } catch (IOException ignored) {
                } finally {
                    if (process == current) responses.offer("@@DEAD@@");
                }
            }, "tonghui-office-reader");
            reader.setDaemon(true);
            reader.start();
            if (!shutdownRegistered) {
                shutdownRegistered = true;
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try {
                        if (input != null) {
                            input.write("EXIT");
                            input.newLine();
                            input.flush();
                        }
                        if (process != null
                                && !process.waitFor(2, TimeUnit.SECONDS)) {
                            process.destroyForcibly();
                        }
                    } catch (Exception ignored) {
                        if (process != null) process.destroyForcibly();
                    }
                }, "tonghui-office-shutdown"));
            }
        }

        private void stop() {
            Process current = process;
            process = null;
            input = null;
            if (current != null) current.destroyForcibly();
            responses.clear();
        }
    }
}
