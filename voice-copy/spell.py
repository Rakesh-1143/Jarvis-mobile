"""English words in Telugu letters, the way they are said in India: one sorted list for the phone.

The copied voice keeps its owner's sound and accent much better when English comes in the letters of an Indian language
(likeness 0.92 instead of 0.70, see README.md). The sounds of the words come from the CMU pronouncing dictionary; words.txt
beside this file wins over it. The app looks words up in the finished list (CopySpell.java) and has rules for the rest.

    python spell.py cmudict.dict words.txt english.txt
"""
import re
import sys

CONSONANTS = dict(B='బ', CH='చ', D='డ', DH='ద', F='ఫ', G='గ', HH='హ', JH='జ', K='క', L='ల', M='మ', N='న', P='ప', R='ర', S='స', SH='ష', T='ట', TH='థ', V='వ', W='వ', Y='య', Z='ज़', ZH='జ')
# Two sounds Telugu has no letter for: z is written with the Hindi letter (the voice reads all Indian letters in one word, and with
# "జ" it says "joom"), and the first sound of "app" as "అ్యా" (with the usual "యా" it says "yap").
# a vowel on its own, and after a consonant
VOWELS = dict(AA=('ఆ', 'ా'), AE=('అ్యా', '్యా'), AH=('అ', ''), AO=('ఆ', 'ా'), AW=('ఔ', 'ౌ'), AY=('ఐ', 'ై'), EH=('ఎ', 'ె'), EY=('ఏ', 'ే'), IH=('ఇ', 'ి'), IY=('ఈ', 'ీ'), OW=('ఓ', 'ో'),
              OY=('ఆయ్', 'ాయ్'), UH=('ఉ', 'ు'), UW=('ఊ', 'ూ'))
# The letters a sound can be written with: only to find out which letter stands for a weak vowel.
LETTERS = dict(B='b', CH='ct', D='d', DH='t', F='fpg', G='gx', HH='hw', JH='jgd', K='ckqx', L='l', M='m', N='nkgp', NG='n', P='p', R='rw', S='scpx', SH='sctx', T='tdp', TH='t', V='vf', W='wuo', Y='yiueo', Z='zsx', ZH='sgz',
               AA='aoe', AE='a', AH='aeiouy', AO='aou', AW='oa', AY='iyea', EH='eaiu', ER='eiouayr', EY='aei', IH='iyeaou', IY='eiya', OW='oaeu', OY='o', UH='uo', UW='uoewi')
# ask, last, class, half, dance: a long "aa" in India, as in Britain
LONG_A = re.compile(r'(?<!p)ask|last(?!l)|fast|past|pass(?!i|e[nr])|class|glass|grass|brass|mask|task|master|cast(?!l)|castle|vast|nast|plaster|bath|path(?!e|o)|half|halv|calf|laugh|staff|draft|craft|shaft|raft|after|chanc|danc|glanc|franc(?!h)|'
                    r'advanc|advantag|branch|plan|grant|slant|chant|exampl|sampl|answer|aunt|command|demand|rather|graph(?!i)|^trans|disast|stand|giraff|grasp|clasp')


def align(word, sounds):
    """for each sound, the place of the letter that stands for it (or None)"""
    n, m = len(sounds), len(word)
    best = [[1e9] * (m + 1) for _ in range(n + 1)]
    best[0][0], came = 0, {}

    def better(i, j, cost, *step):
        if cost < best[i][j]:
            best[i][j], came[i, j] = cost, step
    for i in range(n + 1):
        for j in range(m + 1):
            b = best[i][j]
            if b >= 1e9:
                continue
            if j < m:
                better(i, j + 1, b + 1, i, j, None)
            if i < n:
                if j < m:
                    better(i + 1, j + 1, b + (0 if word[j] in LETTERS[sounds[i]] else 3), i, j, j)
                better(i + 1, j, b + 2, i, j, None)
    out, i, j = [None] * n, n, m
    while (i, j) != (0, 0):
        a, b, k = came[i, j]
        if a < i and k is not None:
            out[a] = k
        i, j = a, b
    return out


def shaped(word, phones):
    """the sounds as they are said in India: a list of sounds without their stress"""
    weak = [p.endswith('0') for p in phones]
    sounds = [p.rstrip('012') for p in phones]
    places = align(word, sounds)
    out, n = [], len(sounds)
    for i, p in enumerate(sounds):
        at = places[i]
        letter = word[at] if at is not None else ''
        around = word[max(0, at - 1):at + 2] if at is not None else ''
        then = sounds[i + 1] if i + 1 < n else ''
        after = sounds[i + 2] if i + 2 < n else ''
        closes = then == 'R' and after not in VOWELS and after != 'ER'  # an r that closes the syllable
        early = weak[i] and i <= 2 and re.match('re|de|be|pre|se|ex|e', word)
        if p == 'AH' and weak[i]:  # weak vowels are said as they are written
            if then == 'L' and re.search(r'le[sd]?$', word) and i + 2 >= n - 1:
                p = 'UH' if sounds[i - 1] in ('B', 'P', 'F', 'V') else 'AH' if re.search(r'[ia]cle', word) else 'IH'  # table, middle, article
            elif letter in ('i', 'y'):
                p = 'IH'
            elif letter == 'e':
                p = 'IH' if early else 'EH' if then in ('N', 'T', 'D', 'S', 'Z', 'L') else 'AH'
            elif then == '':
                p = 'AA'
        elif p == 'IY' and weak[i] and then:
            p = 'IH'  # audio, remind
        elif p == 'IH' and weak[i] and letter == 'e' and i + 2 == n and then in ('D', 'Z', 'T'):
            p = 'EH'  # started
        elif p == 'IH' and letter == 'e' and i == 0:
            p = 'EH'  # eleven, example
        elif p == 'AE' and (LONG_A.search(word) or word.endswith(('astic', 'astics'))):
            p = 'AA'
        if p == 'Z' and word.startswith('trans') and i < 5:
            p = 'S'
        if p == 'D' and letter == 't':
            p = 'T'  # thirty, city
        if p == 'Z' and i == n - 1 and word.endswith('s') and not word.endswith('ss'):
            p = 'S'  # songs
        if p == 'EH' and closes:
            p = 'EY'  # there, care
        if p == 'EY' and 'ai' in around:
            out += ['EH', 'AI']  # rain, mail, air
            continue
        if p == 'AO' and then == 'R' and (i + 2 == n or after == 'Z' or word.endswith('ored') or (after in VOWELS or after == 'ER') and not re.match('orang|forest|foreign|warr|quarr', word)):
            p = 'OW'  # more, doors, story
        if p in ('IH', 'AH') and i + 2 == n and then == 'JH' and word.endswith('age'):
            p = 'EY'  # package
        if p in ('IH', 'IY') and (closes or then == 'R' and 'ea' in around):
            out += ['IH', 'AH']  # near, here, hearing
        elif p == 'IH' and then == 'R' and letter == 'e' and not weak[i]:
            out.append('IY')  # serious, period
        elif p == 'OY' and then and then not in VOWELS:
            out += ['AA', 'IH']  # voice, point
        elif p == 'ER':
            out += ['EH' if at and 'ear' in word[max(0, at - 2):at + 3] else 'AH', 'R']  # search
        elif p in ('UW', 'UH') and letter in ('u', 'e', 'w') and 'o' not in around and i and sounds[i - 1] in ('T', 'D', 'N') and sounds[max(0, i - 2)] != 'S':
            out += ['Y', 'UW']  # duty, tune, new
        else:
            out.append(p)
    return out


def telugu(word, phones):
    sounds, out, before, last = shaped(word, phones), '', None, None  # before: 'c' = a consonant still without its vowel, 'v' = a vowel
    for k, p in enumerate(sounds):
        then = sounds[k + 1] if k + 1 < len(sounds) else None
        if p == 'AI':
            out, before, last = out + 'యి', 'v', 'IH'
        elif p in VOWELS:
            if before == 'c':
                out = out[:-1] + VOWELS[p][1]
            elif before == 'v' and last == 'AW':
                out = re.sub('ఔ$', 'అవ', re.sub('ౌ$', 'వ', out)) + VOWELS[p][1]  # power
            elif before == 'v':
                out += 'య' + ('ా' if p == 'AE' else VOWELS[p][1])
            else:
                out += VOWELS[p][0]
            before, last = 'v', p
        elif p == 'NG' or before == 'v' and (p == 'N' and then in ('K', 'G', 'T', 'D', 'CH', 'JH', 'TH') or p == 'M' and then in ('P', 'B')):
            out += 'ం'
            before = 'm'
            if p == 'NG' and then not in ('K', 'G'):
                out, before = out + 'గ్', 'c'
        else:
            out, before = out + CONSONANTS[p] + '్', 'c'
    return out


def dictionary(path):
    """the words of the CMU dictionary with letters only, each with its first way to say it"""
    out = {}
    for line in open(path, encoding='utf-8'):
        part = line.split('#')[0].split()
        if len(part) > 1 and re.fullmatch("[a-z]+(n't)?", part[0]):
            out[part[0]] = part[1:]
    return out


def own(path):
    """words.txt: "word:how it is written", or several words and ways in one line; # starts a remark"""
    out = {}
    for line in open(path, encoding='utf-8'):
        for pair in line.split('#')[0].split('|'):
            if ':' in pair:
                word, way = pair.split(':')
                out[word.strip()] = way.strip()
    return out


def spelled(cmu, words):
    out = {w: telugu(w.replace("'", ''), p) for w, p in dictionary(cmu).items()}
    out.update(own(words))
    return out


if __name__ == '__main__':
    table = spelled(sys.argv[1], sys.argv[2])
    with open(sys.argv[3], 'w', encoding='utf-8', newline='\n') as f:
        f.writelines(f'{w}\t{table[w]}\n' for w in sorted(table))
    print(len(table), 'words')
