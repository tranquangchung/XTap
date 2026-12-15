#!/usr/bin/env python3
"""Build app/src/main/assets/ipa_en.tgz from a CMUdict file (XTap 1.6.0).

ARPAbet (US) -> IPA. First pronunciation only; "word(2)" variants skipped.
Stress 1/2 becomes a mark (ˈ / ˌ) placed before the consonant run that
precedes the stressed vowel (or right before the vowel itself when no
consonant precedes it).

Usage: python3 tools/build_ipa.py [cmudict.dict] [out.tgz]
"""
import gzip
import sys

# Vowels whose IPA does not depend on stress.
VOWELS = {
    "AA": "ɑ", "AE": "æ", "AO": "ɔ", "AW": "aʊ", "AY": "aɪ", "EH": "ɛ",
    "EY": "eɪ", "IH": "ɪ", "IY": "i", "OW": "oʊ", "OY": "ɔɪ", "UH": "ʊ",
    "UW": "u",
}
# Vowels whose IPA depends on stress: (unstressed, stressed, secondary).
VOWELS_STRESSED = {"AH": ("ə", "ʌ", "ʌ"), "ER": ("ɚ", "ɝ", "ɝ")}
CONSONANTS = {
    "B": "b", "CH": "tʃ", "D": "d", "DH": "ð", "F": "f", "G": "ɡ", "HH": "h",
    "JH": "dʒ", "K": "k", "L": "l", "M": "m", "N": "n", "NG": "ŋ", "P": "p",
    "R": "ɹ", "S": "s", "SH": "ʃ", "T": "t", "TH": "θ", "V": "v", "W": "w",
    "Y": "j", "Z": "z", "ZH": "ʒ",
}
VOWEL_BASES = frozenset(VOWELS) | frozenset(VOWELS_STRESSED)
STRESS_MARK = {1: "ˈ", 2: "ˌ"}


def split_phone(phone):
    """'AH2' -> ('AH', 2); 'B' -> ('B', 0)."""
    if phone[-1].isdigit():
        return phone[:-1], int(phone[-1])
    return phone, 0


def to_ipa(phones):
    """ARPAbet phones -> IPA string with stress marks."""
    phones = [p for p in phones if split_phone(p)[0] in VOWEL_BASES or split_phone(p)[0] in CONSONANTS]
    out = []
    marks = []  # (phone index to insert before, mark)
    for i, phone in enumerate(phones):
        base, stress = split_phone(phone)
        if base in VOWEL_BASES:
            if base in VOWELS_STRESSED:
                out.append(VOWELS_STRESSED[base][stress])
            else:
                out.append(VOWELS[base])
            if stress in STRESS_MARK:
                # Before the consonant run preceding this vowel; if the vowel
                # starts a syllable (word start or after another vowel), right
                # before the vowel.
                j = i
                while j > 0 and split_phone(phones[j - 1])[0] not in VOWEL_BASES:
                    j -= 1
                marks.append((j, STRESS_MARK[stress]))
        else:
            out.append(CONSONANTS[base])
    result = []
    mi = 0
    for i, piece in enumerate(out):
        while mi < len(marks) and marks[mi][0] == i:
            result.append(marks[mi][1])
            mi += 1
        result.append(piece)
    result.extend(m for _, m in marks[mi:])
    return "".join(result)


def main():
    src = sys.argv[1] if len(sys.argv) > 1 else "/tmp/xtap-quicklookup/cmudict.dict"
    # .tgz, not .tsv.gz: AGP decompresses/renames assets ending in .gz.
    dst = sys.argv[2] if len(sys.argv) > 2 else "app/src/main/assets/ipa_en.tgz"
    table = {}
    with open(src, encoding="utf-8") as f:
        for line in f:
            line = line.split("#", 1)[0].strip()  # strip " # ..." comments
            if not line:
                continue
            parts = line.split()
            word, phones = parts[0], parts[1:]
            if "(" in word or word in table:  # skip word(2) variants
                continue
            ipa = to_ipa(phones)
            if ipa:
                table[word.lower()] = ipa
    with gzip.GzipFile(dst, "wb", mtime=0) as f:
        for word in sorted(table):
            f.write(f"{word}\t{table[word]}\n".encode("utf-8"))
    print(f"{len(table)} words -> {dst}")


if __name__ == "__main__":
    main()