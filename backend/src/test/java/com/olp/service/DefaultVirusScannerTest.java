package com.olp.service;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class DefaultVirusScannerTest {

    private final DefaultVirusScanner scanner = new DefaultVirusScanner();

    @Test
    void scan_detectsEicarMzElfCleanAndEmptyOrFailingStreams() {
        assertTrue(scanner.scan(null, "a.pdf").isClean());
        assertTrue(scanner.scan(new ByteArrayInputStream(new byte[0]), "empty.txt").isClean());

        VirusScanner.ScanResult clean = scanner.scan(
                new ByteArrayInputStream("Safe lecture notes".getBytes(StandardCharsets.UTF_8)), "notes.txt");
        assertTrue(clean.isClean());
        assertNull(clean.getThreatName());

        VirusScanner.ScanResult eicar = scanner.scan(
                new ByteArrayInputStream("X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*".getBytes(StandardCharsets.ISO_8859_1)),
                "eicar.txt");
        assertFalse(eicar.isClean());
        assertEquals("EICAR-Test-Signature", eicar.getThreatName());

        VirusScanner.ScanResult mz = scanner.scan(
                new ByteArrayInputStream(new byte[]{0x4D, 0x5A, 0x01, 0x02}), "fake.pdf");
        assertFalse(mz.isClean());
        assertEquals("Win32.Executable.Payload.Blocked", mz.getThreatName());

        VirusScanner.ScanResult elf = scanner.scan(
                new ByteArrayInputStream(new byte[]{0x7F, 0x45, 0x4C, 0x46, 0x01}), "linux.pdf");
        assertFalse(elf.isClean());
        assertEquals("Linux.ELF.Payload.Blocked", elf.getThreatName());

        InputStream failing = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("disk read error");
            }
        };
        assertTrue(scanner.scan(failing, "broken.pdf").isClean());
    }
}
