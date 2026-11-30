<?php
declare(strict_types=1);

/**
 * NorthStream — shared streaming XMLTV parser (Phase 5, plan §10).
 *
 * Used by jobs/import-epg.php (FAST XMLTV feeds) and by
 * jobs/import-epg-grabber.php (iptv-org grabber output) through the same
 * interface, so swapping the guide source does not change the app or API.
 *
 * RULES (plan §10):
 * - Streaming parse with XMLReader only. NEVER load a whole guide into
 *   DOM, and NEVER build a full in-memory array of programmes — guides
 *   are up to ~2.5 days / ~24,000 programmes per source. Programmes are
 *   delivered to the caller in batches via callback.
 * - Accepts a plain .xml file, or a .xml.gz (read through the
 *   compress.zlib:// wrapper — still streaming, still bounded).
 * - XMLTV datetimes ("YYYYMMDDHHMMSS +0000") are parsed to UTC.
 *   All four FAST feeds publish +0000 (verified 2026-11-30); an offset,
 *   when present, is honoured; a missing offset is read as UTC.
 * - Malformed programme elements (missing/unparsable start/stop,
 *   stop <= start, missing channel, empty title) are SKIPPED and
 *   counted, never fatal — one bad element must not kill a 24k guide.
 *
 * A parsed programme is an array:
 *   channel (string, guide channel id), title, description (?string),
 *   sub_title (?string), icon (?string, icon/@src),
 *   categories (string[]), episode_nums (array of ['system','value']),
 *   start (string 'Y-m-d H:i:s' UTC), end (same),
 *   start_ts (int unix), end_ts (int unix).
 * sub_title / episode_nums are parsed but NOT stored by the importer
 * (the frozen Phase 5 schema + guide API contract have no field for
 * them); they are yielded so a later phase can use them without
 * re-parsing. categories are stored as JSON; only Pluto publishes
 * <category> today.
 */
final class EpgParser
{
    public const DEFAULT_BATCH_SIZE = 500;

    /**
     * Stream-parse an XMLTV file in a single pass.
     *
     * @param string   $path            .xml or .xml.gz file path.
     * @param callable $onChannel       fn(string $id, string $displayName): void
     * @param callable $onProgrammeBatch fn(array $batch): void — $batch is a
     *                                  list of parsed programme arrays.
     * @param int      $batchSize       programmes per callback invocation.
     * @param int      $skipProgrammes  programme elements to skip before the
     *                                  first callback (resume support: the
     *                                  importer re-streams and skips what a
     *                                  previous invocation already stored).
     * @return array{channels:int, programmes:int, skipped:int, skipped_malformed:int, stopped:bool}
     *         channels = <channel> elements seen; programmes = programme
     *         elements yielded (valid); skipped = valid elements skipped
     *         via $skipProgrammes; skipped_malformed = elements dropped;
     *         stopped = true when a batch callback returned false.
     *         A batch callback may return false to stop the parse early
     *         (chunk-budget / resume support in the importer).
     * @throws RuntimeException when the file cannot be opened or is not XMLTV.
     */
    public static function parse(
        string $path,
        callable $onChannel,
        callable $onProgrammeBatch,
        int $batchSize = self::DEFAULT_BATCH_SIZE,
        int $skipProgrammes = 0
    ): array {
        if ($batchSize < 1) {
            $batchSize = self::DEFAULT_BATCH_SIZE;
        }
        if ($skipProgrammes < 0) {
            $skipProgrammes = 0;
        }

        $uri = $path;
        if (str_ends_with(strtolower($path), '.gz')) {
            $uri = 'compress.zlib://' . $path;
        }
        if (!is_file($path)) {
            throw new RuntimeException('EPG file not found: ' . $path);
        }

        $reader = new XMLReader();
        $prevUseErrors = libxml_use_internal_errors(true);
        try {
            if (!$reader->open($uri)) {
                throw new RuntimeException('Cannot open EPG file: ' . $path);
            }

            $stats = ['channels' => 0, 'programmes' => 0, 'skipped' => 0, 'skipped_malformed' => 0, 'stopped' => false];
            $batch = [];
            $sawTv = false;
            $stop = false;

            while (!$stop && $reader->read()) {
                if ($reader->nodeType !== XMLReader::ELEMENT) {
                    continue;
                }
                if ($reader->name === 'tv') {
                    $sawTv = true;
                    continue;
                }
                if ($reader->name === 'channel') {
                    $id = (string) ($reader->getAttribute('id') ?? '');
                    if ($id === '') {
                        continue;
                    }
                    $displayName = self::readChannelDisplayName($reader);
                    $stats['channels']++;
                    $onChannel($id, $displayName);
                    continue;
                }
                if ($reader->name === 'programme') {
                    $programme = self::readProgramme($reader);
                    if ($programme === null) {
                        $stats['skipped_malformed']++;
                        continue;
                    }
                    if ($stats['skipped'] < $skipProgrammes) {
                        $stats['skipped']++;
                        continue;
                    }
                    $batch[] = $programme;
                    $stats['programmes']++;
                    if (count($batch) >= $batchSize) {
                        // A batch callback may return false to stop the
                        // parse early (chunk-budget / resume support).
                        if ($onProgrammeBatch($batch) === false) {
                            $stats['stopped'] = true;
                            $stop = true;
                        }
                        $batch = [];
                    }
                }
            }

            if (!$stop && $batch !== []) {
                if ($onProgrammeBatch($batch) === false) {
                    $stats['stopped'] = true;
                }
            }
            if (!$sawTv) {
                throw new RuntimeException('Not an XMLTV file (no <tv> root): ' . $path);
            }
            return $stats;
        } finally {
            $reader->close();
            libxml_use_internal_errors($prevUseErrors);
            libxml_clear_errors();
        }
    }

    /**
     * Count channels + programmes in a file without storing anything.
     * Used by the importer's fetch stage (floor validation) and by the
     * grabber wrapper (non-zero programme check).
     *
     * @return array{channels:int, programmes:int, skipped_malformed:int}
     */
    public static function countOnly(string $path): array
    {
        $stats = self::parse(
            $path,
            static function (string $id, string $name): void {},
            static function (array $batch): void {},
            self::DEFAULT_BATCH_SIZE
        );
        return [
            'channels' => $stats['channels'],
            'programmes' => $stats['programmes'],
            'skipped_malformed' => $stats['skipped_malformed'],
        ];
    }

    /**
     * Gunzip $gzPath to $outPath (streaming, bounded memory).
     * @return bool true on success.
     */
    public static function gunzip(string $gzPath, string $outPath): bool
    {
        $in = @gzopen($gzPath, 'rb');
        if ($in === false) {
            return false;
        }
        $out = @fopen($outPath, 'wb');
        if ($out === false) {
            gzclose($in);
            return false;
        }
        try {
            while (!gzeof($in)) {
                $chunk = gzread($in, 65536);
                if ($chunk === false) {
                    return false;
                }
                if ($chunk !== '' && fwrite($out, $chunk) === false) {
                    return false;
                }
            }
            return true;
        } finally {
            fclose($out);
            gzclose($in);
        }
    }

    /**
     * Parse an XMLTV datetime to a UTC DateTimeImmutable.
     * Accepts "YYYYMMDDHHMMSS +0000", "...Z", or no offset (read as UTC).
     * Returns null when the value is malformed.
     */
    public static function parseDateTime(string $raw): ?DateTimeImmutable
    {
        $raw = trim($raw);
        if (!preg_match('/^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})(?:\s+([+-]\d{2}:?\d{2})|Z)?$/', $raw, $m)) {
            return null;
        }
        [$full, $y, $mo, $d, $h, $mi, $s] = $m;
        $offset = $m[7] ?? '+0000';
        $offset = str_replace(':', '', $offset);
        try {
            $dt = new DateTimeImmutable(
                sprintf('%04d-%02d-%02d %02d:%02d:%02d %s', (int) $y, (int) $mo, (int) $d, (int) $h, (int) $mi, (int) $s, $offset)
            );
        } catch (Throwable) {
            return null;
        }
        // Reject impossible dates DateTime silently normalises (e.g. month 13).
        if ((int) $dt->format('Y') !== (int) $y || (int) $dt->format('m') !== (int) $mo
            || (int) $dt->format('d') !== (int) $d) {
            return null;
        }
        return $dt->setTimezone(new DateTimeZone('UTC'));
    }

    /** Read the <display-name> of a <channel> element (reader is on it). */
    private static function readChannelDisplayName(XMLReader $reader): string
    {
        if ($reader->isEmptyElement) {
            return '';
        }
        $depth = $reader->depth;
        $name = '';
        while ($reader->read()) {
            if ($reader->nodeType === XMLReader::END_ELEMENT
                && $reader->depth === $depth && $reader->name === 'channel') {
                break;
            }
            if ($reader->nodeType === XMLReader::ELEMENT && $reader->name === 'display-name') {
                $name = trim($reader->readString());
                if ($name !== '') {
                    // Keep consuming to the end of the channel element.
                    continue;
                }
            }
        }
        return $name;
    }

    /**
     * Read one <programme> element (reader is on its start tag).
     * Returns the normalised programme array, or null when malformed.
     */
    private static function readProgramme(XMLReader $reader): ?array
    {
        $channelId = (string) ($reader->getAttribute('channel') ?? '');
        $startRaw = (string) ($reader->getAttribute('start') ?? '');
        $stopRaw = (string) ($reader->getAttribute('stop') ?? '');
        if ($channelId === '' || $startRaw === '' || $stopRaw === '') {
            self::skipElement($reader, 'programme');
            return null;
        }
        $start = self::parseDateTime($startRaw);
        $end = self::parseDateTime($stopRaw);
        if ($start === null || $end === null || $end <= $start) {
            self::skipElement($reader, 'programme');
            return null;
        }

        $title = null;
        $desc = null;
        $subTitle = null;
        $icon = null;
        $categories = [];
        $episodeNums = [];

        if ($reader->isEmptyElement) {
            return null; // No title at all.
        }
        $depth = $reader->depth;
        while ($reader->read()) {
            if ($reader->nodeType === XMLReader::END_ELEMENT
                && $reader->depth === $depth && $reader->name === 'programme') {
                break;
            }
            if ($reader->nodeType !== XMLReader::ELEMENT) {
                continue;
            }
            switch ($reader->name) {
                case 'title':
                    $text = trim($reader->readString());
                    if ($text !== '' && $title === null) {
                        $title = $text;
                    }
                    break;
                case 'desc':
                    $text = trim($reader->readString());
                    if ($text !== '' && $desc === null) {
                        $desc = $text;
                    }
                    break;
                case 'sub-title':
                    $text = trim($reader->readString());
                    if ($text !== '' && $subTitle === null) {
                        $subTitle = $text;
                    }
                    break;
                case 'icon':
                    $src = trim((string) ($reader->getAttribute('src') ?? ''));
                    if ($src !== '' && $icon === null) {
                        $icon = $src;
                    }
                    break;
                case 'category':
                    $text = trim($reader->readString());
                    if ($text !== '' && !in_array($text, $categories, true)) {
                        $categories[] = $text;
                    }
                    break;
                case 'episode-num':
                    $system = (string) ($reader->getAttribute('system') ?? '');
                    $text = trim($reader->readString());
                    if ($text !== '') {
                        $episodeNums[] = ['system' => $system, 'value' => $text];
                    }
                    break;
                default:
                    // Unknown child (date, rating, live, series-id, ...):
                    // readString() is NOT called — the loop keeps walking
                    // the subtree and returns at </programme>.
                    break;
            }
        }

        if ($title === null || $title === '') {
            return null;
        }

        return [
            'channel' => $channelId,
            'title' => mb_substr($title, 0, 512),
            'description' => $desc === null ? null : mb_substr($desc, 0, 60000),
            'sub_title' => $subTitle,
            'icon' => $icon === null ? null : mb_substr($icon, 0, 1024),
            'categories' => $categories,
            'episode_nums' => $episodeNums,
            'start' => $start->format('Y-m-d H:i:s'),
            'end' => $end->format('Y-m-d H:i:s'),
            'start_ts' => $start->getTimestamp(),
            'end_ts' => $end->getTimestamp(),
        ];
    }

    /** Consume the rest of the current element (reader is on its start tag). */
    private static function skipElement(XMLReader $reader, string $name): void
    {
        if ($reader->isEmptyElement) {
            return;
        }
        $depth = $reader->depth;
        while ($reader->read()) {
            if ($reader->nodeType === XMLReader::END_ELEMENT
                && $reader->depth === $depth && $reader->name === $name) {
                break;
            }
        }
    }
}
