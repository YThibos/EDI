package io.github.ythibos.edi.adapter.gitleaks;

import java.util.stream.Stream;

enum SkippedSignature {
    ZIP("PK\3\4"),
    RAR("Rar!\u001a\7\1"),
    BZIP2("BZh"),
    LZIP("LZIP"),
    CABINET("MSCF"),
    INSTALLER_CABINET("ISc("),
    UNIX_ARCHIVE("!<arch>\n"),
    TAR("-".repeat(257) + "ustar"),
    ISO_IMAGE("-".repeat(32_769) + "CD001"),
    PDF("%PDF-1.7"),
    RICH_TEXT("{\\rtf1"),
    POSTSCRIPT("%!"),
    WINDOWS_PROGRAM("MZ"),
    LINUX_PROGRAM("\u007fELF" + "-".repeat(50)),
    ANDROID_PROGRAM("dex\n" + "-".repeat(32) + "p"),
    OPTIMISED_ANDROID_PROGRAM("dey\n" + "-".repeat(36) + "dex\n" + "-".repeat(32) + "p" + "-".repeat(30)),
    WEB_ASSEMBLY("\0asm\1\0\0\0"),
    FLASH("FWS"),
    COMPRESSED_FLASH("CWS"),
    CHROME_EXTENSION("Cr24"),
    EMBEDDED_FONT("-".repeat(8) + "\2\0\1" + "-".repeat(23) + "LP"),
    WEB_FONT("wOFF\0\1\0\0"),
    SECOND_WEB_FONT("wOF2\0\1\0\0"),
    TRUETYPE_FONT("\0\1\0\0\0"),
    OPENTYPE_FONT("OTTO\0"),
    NES_GAME("NES\u001a"),
    SQLITE_DATABASE("SQLi"),
    MEDICAL_IMAGE("-".repeat(128) + "DICM");

    private final String opening;

    SkippedSignature(String opening) {
        this.opening = opening;
    }

    static Stream<SkippedSignature> inAPrintableString() {
        return Stream.of(values()).filter(signature -> signature.opening.chars().allMatch(symbol -> symbol >= ' ' && symbol <= '~'));
    }

    static Stream<SkippedSignature> inATextFileToGit() {
        return Stream.of(values()).filter(signature -> signature.opening.indexOf('\0') < 0);
    }

    static Stream<SkippedSignature> inABinaryFileToGit() {
        return Stream.of(values()).filter(signature -> signature.opening.indexOf('\0') >= 0);
    }

    String opens(String text) {
        return opening + text;
    }

    int lines() {
        return (int) opening.chars().filter(symbol -> symbol == '\n').count();
    }
}
