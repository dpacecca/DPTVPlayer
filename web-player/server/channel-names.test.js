import assert from 'node:assert/strict';
import { test } from 'node:test';
import { cleanChannelName as clean } from './channel-names.js';

// The cases of core's ChannelNameCleanupTest, so the web player cleans a name as the TVs do.

test('country prefixes in every tagged form are removed', () => {
  assert.equal(clean('UK: News One'), 'News One');
  assert.equal(clean('UK| News One'), 'News One');
  assert.equal(clean('|UK| News One'), 'News One');
  assert.equal(clean('[US] News One'), 'News One');
  assert.equal(clean('(US) News One'), 'News One');
  assert.equal(clean('DE | News One'), 'News One');
  assert.equal(clean('FR:News One'), 'News One');
});

test('channel label prefixes are removed', () => {
  assert.equal(clean('VIP: News One'), 'News One');
  assert.equal(clean('TV: Kids'), 'Kids');
  assert.equal(clean('NEWS: Tonight'), 'Tonight');
  assert.equal(clean('PRIME: News One'), 'News One');
  assert.equal(clean('NOW: News One'), 'News One');
  assert.equal(clean('SPORTS: Channel'), 'Channel');
});

test('label words are only a prefix when they end in a colon', () => {
  assert.equal(clean('PRIME News One'), 'PRIME News One');
  assert.equal(clean('News One'), 'News One');
  assert.equal(clean('BBC News'), 'BBC News');
  assert.equal(clean('Sky Sports News'), 'Sky Sports News');
  assert.equal(clean('Nature TV'), 'Nature TV');
  assert.equal(clean('Kids Zone'), 'Kids Zone');
  assert.equal(clean('Sports: Sports Arena'), 'Sports Arena');
  assert.equal(clean('Box VIP: Two'), 'Box VIP: Two');
});

test('unknown plain labels stay as-is', () => {
  assert.equal(clean('CUSTOM: News One'), 'CUSTOM: News One');
  assert.equal(clean('US - News One'), 'US - News One');
});

test('a dash inside a word is not a prefix', () => {
  assert.equal(clean('AB-TV Music'), 'AB-TV Music');
  assert.equal(clean('News One'), 'News One');
});

test('bare quality tags are removed from the end, but bracketed tags are preserved', () => {
  assert.equal(clean('News One HD'), 'News One');
  assert.equal(clean('Planet Wild [4K]'), 'Planet Wild [4K]');
  assert.equal(clean('Planet Wild (UHD)'), 'Planet Wild (UHD)');
  assert.equal(clean('Sports Arena FHD HEVC'), 'Sports Arena');
  assert.equal(clean('Sports Arena - HD'), 'Sports Arena');
  assert.equal(clean('Movies Plus 1080p'), 'Movies Plus');
  assert.equal(clean('Channel 60 FPS'), 'Channel 60');
  assert.equal(clean('Stream [1080p]'), 'Stream [1080p]');
});

test('FPS is removed from the end of a name, alone or with other quality tags', () => {
  assert.equal(clean('Sports Arena FPS'), 'Sports Arena');
  assert.equal(clean('Sky Sports 1 FPS'), 'Sky Sports 1');
  assert.equal(clean('Match Day - FPS'), 'Match Day');
  assert.equal(clean('CNN HD FPS'), 'CNN');
  assert.equal(clean('CNN FPS HD'), 'CNN');
  assert.equal(clean('channel 60 fps'), 'channel 60');
  assert.equal(clean('UK| Match Day 4K FPS'), 'Match Day');
  assert.equal(clean('FPS Zone'), 'FPS Zone');
  assert.equal(clean('Show 50FPS'), 'Show 50FPS');
  assert.equal(clean('Show [FPS]'), 'Show [FPS]');
  assert.equal(clean('FPS'), 'FPS');
});

test('a label prefix and a trailing FPS come off together', () => {
  assert.equal(clean('VIP: TNT SPORTS 1 FPS'), 'TNT SPORTS 1');
  assert.equal(clean('VIP: TNT SPORTS 4 FPS'), 'TNT SPORTS 4');
  assert.equal(clean('SKY SPORTS PREMIER LEAGUE'), 'SKY SPORTS PREMIER LEAGUE');
});

test('stacked label prefixes all come off', () => {
  assert.equal(clean('PRIME: NOW: VIP: Show'), 'Show');
  assert.equal(clean('NOW: Match Day FPS'), 'Match Day');
});

test('the resolution tag DPTVServer appends is kept for every label it writes', () => {
  for (const label of ['2160p', '1440p', '1080p', '720p', '576p', '480p', '360p', '240p', 'SD']) {
    assert.equal(clean(`CNN [${label}]`), `CNN [${label}]`);
    assert.equal(clean(`UK| News One [${label}]`), `News One [${label}]`);
    assert.equal(clean(`VIP: TNT SPORTS 1 [${label}]`), `TNT SPORTS 1 [${label}]`);
  }
});

test('bare quality tags before the appended resolution tag are removed, the tag stays', () => {
  assert.equal(clean('VIP: TNT SPORTS 1 FPS [1080p]'), 'TNT SPORTS 1 [1080p]');
  assert.equal(clean('CNN HD [720p]'), 'CNN [720p]');
  assert.equal(clean('CNN HD FPS [2160p]'), 'CNN [2160p]');
  assert.equal(clean('Channel 60 FPS [1080p]'), 'Channel 60 [1080p]');
  assert.equal(clean('Show [HD] [1080p]'), 'Show [HD] [1080p]');
  assert.equal(clean('NEWSHD [1080p]'), 'NEWSHD [1080p]');
  assert.equal(clean('4K Nature [1080p]'), '4K Nature [1080p]');
});

test('4K in the middle or at the start of a name is kept', () => {
  assert.equal(clean('4K Nature Channel'), '4K Nature Channel');
  assert.equal(clean('Nature 4K Channel'), 'Nature 4K Channel');
  assert.equal(clean('Nature 4K Channel HD'), 'Nature 4K Channel');
});

test('quality letters that are part of a word or bare numbers are kept', () => {
  assert.equal(clean('NEWSHD'), 'NEWSHD');
  assert.equal(clean('Channel 720'), 'Channel 720');
  assert.equal(clean('Radio SDX'), 'Radio SDX');
});

test('prefix and quality together', () => {
  assert.equal(clean('UK| News One HD'), 'News One');
  assert.equal(clean('uk| news one hd'), 'news one');
});

test('a name that is only a prefix or only a tag keeps the provider\'s spelling', () => {
  assert.equal(clean('UK:'), 'UK:');
  assert.equal(clean('DE| '), 'DE| ');
  assert.equal(clean('HD'), 'HD');
  assert.equal(clean('UK | HD'), 'UK | HD');
});

test('non-Latin names are cleaned around, never inside', () => {
  assert.equal(clean('Первый канал HD'), 'Первый канал');
  assert.equal(clean('Первый канал'), 'Первый канал');
  assert.equal(clean('AR: قناة الأخبار'), 'قناة الأخبار');
  assert.equal(clean('中央电视台 4K'), '中央电视台');
  assert.equal(clean('ΕΡΤ 1'), 'ΕΡΤ 1');
  assert.equal(clean('ТВ: Новости'), 'ТВ: Новости');
});

test('a name\'s own punctuation at the end is not trimmed', () => {
  assert.equal(clean('Fun Channel!'), 'Fun Channel!');
  assert.equal(clean('Channel 5.'), 'Channel 5.');
});

test('event marks before a bar are not countries and stay', () => {
  for (const mark of ['NEXT', 'Next', 'Live', 'LIVE', 'End', 'ENDED', 'NFL', 'UEFA']) {
    assert.equal(clean(`${mark} | Reds vs. Blues`), `${mark} | Reds vs. Blues`);
  }
  assert.equal(clean('GB| Reds vs. Blues'), 'Reds vs. Blues');
});

test('sport, adult and country-language labels ending in a colon are removed', () => {
  assert.equal(clean('NBA: Club TV'), 'Club TV');
  assert.equal(clean('L1: Harbour United'), 'Harbour United');
  assert.equal(clean('CA EN: Sports One [720p]'), 'Sports One [720p]');
  assert.equal(clean('ADULT: Late Night'), 'Late Night');
  assert.equal(clean('F1: F1-TV'), 'F1-TV');
});
