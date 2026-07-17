# Baked Suffix Array Index

`baked-suffix-array-index` is a small Java library for exact substring search over data that is built once and queried
many times. Callers add key/value pairs to a builder, build the index, and then share the built index for read-only
lookup. If the source data changes, build a replacement index from a fresh builder.

```java
BakedSuffixArrayIndex<String> index = BakedSuffixArrayIndex.<String>builder()
        .put("red copper ingot", "item-1")
        .put("blue copper wire", "item-2")
        .build();

Collection<String> results = index.getSearchResults("copper");
```

## Coordinates

```xml
<dependency>
    <groupId>net.mezzdev</groupId>
    <artifactId>baked-suffix-array-index</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## What It Does

The index maps caller-provided Java `String` keys to caller-provided values. A search returns values whose key contains
the query token exactly, using Java `String` substring semantics over UTF-16 code units.

Two lookup styles are available:

```java
Collection<T> results = index.getSearchResults(token);

index.getSearchResults(token, resultsCollection -> {
    // Consume broad result sets without requiring the caller-facing API to promise a specific collection type.
});
```

`getAllElements()` returns all indexed values. Search results and all-elements results are de-duplicated by object
identity (`==`), not `equals`. If the same value object is indexed under multiple keys, it appears once. If two distinct
objects are equal according to `equals`, both can appear.

Result iteration order is intentionally unspecified.

## Examples

For the examples below, assume this index:

```java
BakedSuffixArrayIndex<String> index = BakedSuffixArrayIndex.<String>builder()
        .put("banana", "fruit-0")
        .put("bandana", "cloth-1")
        .put("cabana", "hut-2")
        .build();
```

Returned values are shown as sets because iteration order is unspecified.

| Query token | Returned values | Notes |
| --- | --- | --- |
| `ana` | `{fruit-0, cloth-1, hut-2}` | Found wherever the exact substring appears. |
| `ba` | `{fruit-0, cloth-1, hut-2}` | Found at the start of `banana` and `bandana`, and inside `cabana`. |
| `bana` | `{fruit-0, hut-2}` | `banana` starts with it; `cabana` contains it; `bandana` does not. |
| `nda` | `{cloth-1}` | Matches a middle substring in one key. |
| `bandanas` | empty | Longer than any matching substring in the indexed keys. |
| `ANA` | empty | Matching is case-sensitive. |
| empty string | empty | Empty search tokens intentionally return no results. |

Key boundaries are not searchable. If an index contains `"abc" -> "first"` and `"def" -> "second"`, searching for
`cd` returns no results even though `c` ends one key and `d` begins the next key.

## When To Use It

Use this library for:

- Data that is stable while it is being queried, even if the application occasionally rebuilds the index after a batch
  of changes.
- Exact substring search over labels, names, descriptions, identifiers, metadata fields, and other strings.
- Experiments with memory-conscious baked indexes.
- Read-heavy workloads where build time and memory are paid upfront.
- Longer substring queries where suffix-array binary search can narrow the matching suffix range effectively.

Avoid it for:

- Frequent runtime mutation.
- Ranking or relevance scoring.
- Fuzzy search, edit-distance search, or approximate matching.
- Locale-aware search.
- Tokenized search or stemming.
- Case folding or Unicode normalization unless callers normalize input before indexing and searching.
- Returning match positions, spans, offsets, or per-occurrence results.
- Extremely broad short-query workloads where scanning and consuming very large match ranges is unacceptable.
- Very large interactive indexes where one- and two-character searches must run on every keystroke with very low latency.

## What A Suffix Array Is

A suffix is the part of a string from some position to the end. For `banana`, the suffixes include `banana`, `anana`,
`nana`, `ana`, `na`, and `a`.

A suffix array stores the starting positions of those suffixes after sorting the suffixes lexicographically, which means
in dictionary or alphabetical order. For `banana`, the sorted suffixes are `a`, `ana`, `anana`, `banana`, `na`, and
`nana`, so the suffix array stores the positions where those suffixes start.

To find a substring, the index binary-searches the sorted suffixes. Binary search is the same idea as looking up a word
in a dictionary by repeatedly jumping to the half where the word could be. After finding the group of suffixes that start
with the query token, the index maps their text positions back to indexed values.

This implementation concatenates all keys into one encoded integer text with a separator between keys, so matches cannot
cross key boundaries. Encoded means that each Java UTF-16 `char` value is stored as `char + 1`, reserving `0` for
separators and out-of-range comparisons.

The built index stores the encoded text, the suffix array, a text-position-to-value-id mapping, and the caller-provided
value references. It does not retain the original key strings after build.

Here is what `build()` creates conceptually as entries are added. The one-, two-, and three-key snapshots below show
separate built indexes after the first entry, first two entries, and all three entries. The words are chosen to show
shared substrings across keys and repeated substrings within a key. The real implementation stores encoded integer
arrays, but the text is shown with `\0` separators for readability.

The key point is that `suffixArray[]` stores text positions, not strings. `suffixArray[0]` is the starting position of
the first suffix in sorted order, `suffixArray[1]` is the starting position of the second suffix in sorted order, and so
on. The suffix strings shown below are just a readable way to explain what those positions point at.

Internally, a suffix continues through the rest of the concatenated text array, but the examples show only the part up to
the first `\0` separator because search tokens cannot match past that separator.

With one key, after `put("banana", "fruit-0")`:

```text
encoded text
  banana\0

values[]
  0 -> "fruit-0"

text positions to value ids
  0 b -> 0
  1 a -> 0
  2 n -> 0
  3 a -> 0
  4 n -> 0
  5 a -> 0
  6 \0 -> no value

suffixArray[]
  0 -> text pos 6 -> "\0"
  1 -> text pos 5 -> "a\0"
  2 -> text pos 3 -> "ana\0"
  3 -> text pos 1 -> "anana\0"
  4 -> text pos 0 -> "banana\0"
  5 -> text pos 4 -> "na\0"
  6 -> text pos 2 -> "nana\0"
```

For example, `suffixArray[2] = 3` means the third sorted suffix starts at text position `3`, which is the `a` in
`banana` that begins the suffix `ana\0`.

With two keys, after also adding `put("bandana", "cloth-1")`:

```text
encoded text
  banana\0bandana\0

values[]
  0 -> "fruit-0"
  1 -> "cloth-1"

text positions to value ids
  0..5   -> 0
  6      -> no value
  7..13  -> 1
  14     -> no value

suffixArray[]
   0 -> text pos 14 -> "\0"
   1 -> text pos 6  -> "\0"
   2 -> text pos 13 -> "a\0"
   3 -> text pos 5  -> "a\0"
   4 -> text pos 11 -> "ana\0"
   5 -> text pos 3  -> "ana\0"
   6 -> text pos 1  -> "anana\0"
   7 -> text pos 8  -> "andana\0"
   8 -> text pos 0  -> "banana\0"
   9 -> text pos 7  -> "bandana\0"
  10 -> text pos 10 -> "dana\0"
  11 -> text pos 12 -> "na\0"
  12 -> text pos 4  -> "na\0"
  13 -> text pos 2  -> "nana\0"
  14 -> text pos 9  -> "ndana\0"
```

With three keys, after also adding `put("cabana", "hut-2")`:

```text
encoded text
  banana\0bandana\0cabana\0

values[]
  0 -> "fruit-0"
  1 -> "cloth-1"
  2 -> "hut-2"

text positions to value ids
  0..5   -> 0
  6      -> no value
  7..13  -> 1
  14     -> no value
  15..20 -> 2
  21     -> no value

suffixArray[]
   0 -> text pos 21 -> "\0"
   1 -> text pos 6  -> "\0"
   2 -> text pos 14 -> "\0"
   3 -> text pos 20 -> "a\0"
   4 -> text pos 5  -> "a\0"
   5 -> text pos 13 -> "a\0"
   6 -> text pos 16 -> "abana\0"
   7 -> text pos 18 -> "ana\0"
   8 -> text pos 3  -> "ana\0"
   9 -> text pos 11 -> "ana\0"
  10 -> text pos 1  -> "anana\0"
  11 -> text pos 8  -> "andana\0"
  12 -> text pos 17 -> "bana\0"
  13 -> text pos 0  -> "banana\0"
  14 -> text pos 7  -> "bandana\0"
  15 -> text pos 15 -> "cabana\0"
  16 -> text pos 10 -> "dana\0"
  17 -> text pos 19 -> "na\0"
  18 -> text pos 4  -> "na\0"
  19 -> text pos 12 -> "na\0"
  20 -> text pos 2  -> "nana\0"
  21 -> text pos 9  -> "ndana\0"
```

These full arrays show the important property: every possible starting position is sorted by the suffix beginning there,
and each non-separator starting position maps back to the value id for the key that owns that text position. Rows that
look identical after truncating at `\0` can still have a stable internal order because the full suffix continues after
that separator.

Because the suffix array is sorted, all suffixes that begin with the same query token appear next to each other. A short
lookup such as `ba` binary-searches for that contiguous range.

A compact lookup summary for `ba` is:

```text
query: "ba"
matching suffix-array range: [12, 15)
text positions: {17, 0, 7}
value ids: {2, 0, 1}
returned values include: {hut-2, fruit-0, cloth-1}
```

A compact lookup summary for `bana` is:

```text
query: "bana"
matching suffix-array range: [12, 14)
text positions: {17, 0}
value ids: {2, 0}
returned values include: {hut-2, fruit-0}
```

The longer trace below shows how binary search finds the `ba` range:

```text
query: "ba"

find the first matching suffix-array index
  search window [0, 22), midpoint 11
    suffixArray[11] = 8 -> "andana\0"
    miss: "andana\0" sorts before "ba", so the first match must be after index 11
  search window [12, 22), midpoint 17
    suffixArray[17] = 19 -> "na\0"
    miss: "na\0" sorts after "ba", so the first match must be before index 17
  search window [12, 17), midpoint 14
    suffixArray[14] = 7 -> "bandana\0"
    hit: starts with "ba", so keep searching left for the first hit
  search window [12, 14), midpoint 13
    suffixArray[13] = 0 -> "banana\0"
    hit: starts with "ba", so keep searching left for the first hit
  search window [12, 13), midpoint 12
    suffixArray[12] = 17 -> "bana\0"
    hit: starts with "ba", so keep searching left for the first hit
  search window is now empty at index 12, so the first match is suffixArray[12]

find the first suffix-array index after the matches
  search window [12, 22), midpoint 17
    suffixArray[17] = 19 -> "na\0"
    miss: "na\0" sorts after "ba", so the end of the match range must be before index 17
  search window [12, 17), midpoint 14
    suffixArray[14] = 7 -> "bandana\0"
    hit: starts with "ba", so the end of the match range must be after index 14
  search window [15, 17), midpoint 16
    suffixArray[16] = 10 -> "dana\0"
    miss: "dana\0" sorts after "ba", so the end of the match range must be before index 16
  search window [15, 16), midpoint 15
    suffixArray[15] = 15 -> "cabana\0"
    miss: "cabana\0" sorts after "ba", so the end of the match range must be before index 15
  search window is now empty at index 15, so the first index after the matches is suffixArray[15]

matching suffix range
  suffixArray[12] = 17 -> "bana\0"       -> value id 2 -> "hut-2"
  suffixArray[13] = 0  -> "banana\0"     -> value id 0 -> "fruit-0"
  suffixArray[14] = 7  -> "bandana\0"    -> value id 1 -> "cloth-1"

returned values include:
  "hut-2"
  "fruit-0"
  "cloth-1"
```

The returned order is still unspecified; it should not be treated as suffix-array order.

A longer lookup such as `bana` narrows the range further:

```text
query: "bana"

matching suffix range
  suffixArray[12] = 17 -> "bana\0"       -> value id 2 -> "hut-2"
  suffixArray[13] = 0  -> "banana\0"     -> value id 0 -> "fruit-0"

nearby non-match
  suffixArray[14] = 7  -> "bandana\0"    -> starts with "band", not "bana"

returned values include:
  "hut-2"
  "fruit-0"
```

The suffix starting in `bandana` is not in the `bana` range because its fourth character is `d`, not `a`.

## Why A Builder And Immutable Index

Suffix arrays are baked structures. Adding, removing, or changing one key after `build()` can change the concatenated
encoded text, separator positions, and text-position-to-value-id mapping. The suffix array is also globally sorted, so a
single inserted key can change ordering across the whole suffix array instead of only appending local entries.
Supporting runtime mutation would effectively mean rebuilding the index.

The builder keeps mutation isolated to construction. Once built, the index can use plain arrays for lookup and can be
shared safely between threads.

## Complexity And Memory

Let:

- `N` be the total encoded text length: the total number of UTF-16 code units across indexed keys, plus one separator
  per key/value pair.
- `m` be the query token length.

| Operation | Cost | Comment |
| --- | --- | --- |
| Build index | `O(N log N)` | Sorts all suffixes of the encoded text. |
| Built memory | `O(N)` | Stores the encoded text, suffix array, text-position mapping, and value references. |
| Lookup | `O(m log N + N)` | Binary-searches suffix bounds, then may scan all suffix-array entries for broad queries. |

Build time is `O(N log N)` because the current suffix-array construction sorts by progressively longer prefixes of each
suffix. Build-time working memory is also linear in `N`, plus a counting array sized for the larger of the UTF-16
alphabet and the text length.

The memory bound has a larger constant factor than a plain list of entries because the built index keeps several arrays:
encoded text, suffix array, text-position-to-value mapping, and value references. It is still `O(N)` because `N`
includes one separator per indexed entry.

Empty tokens return immediately. Non-empty queries binary-search the suffix array with token comparisons, then scan the
matching suffix range and de-duplicate values by identity while collecting results. Result collection is included in the
`O(N)` part of the lookup bound because the matching suffix range can contain at most `N` suffix-array entries.

Short or common queries like `a` can approach the worst case because they may match a large suffix range, and each
matching suffix position must be mapped back to a value and de-duplicated by identity. Longer or more selective queries
usually scan a much smaller range.

## Thread Safety

Built indexes are immutable and safe to share between threads. Builders are mutable and should not be shared without
external synchronization.

## Unicode

Matching uses exact Java `String` substring semantics over UTF-16 code units. The library does not perform Unicode
normalization, locale-aware comparison, case folding, tokenization, stemming, or code-point-aware segmentation.

## References

The core data structure is based on suffix arrays as introduced by Udi Manber and Gene Myers in "Suffix Arrays: A New
Method for On-Line String Searches". The multi-key layout is related to generalized suffix arrays for multiple strings,
especially Fei Shi's "Suffix Arrays for Multiple Strings: A Method for On-Line Multiple String Searches".

This library uses the practical suffix-array, separator, and position-mapping ideas from that lineage for immutable
key/value substring lookup.

- Udi Manber and Gene Myers. "Suffix Arrays: A New Method for On-Line String Searches." SIAM Journal on Computing,
  22(5), 935-948, 1993. DOI: <https://doi.org/10.1137/0222058>.
- Fei Shi. "Suffix Arrays for Multiple Strings: A Method for On-Line Multiple String Searches." ASIAN 1996, Lecture
  Notes in Computer Science 1179, 11-22, 1996. Bibliographic record:
  <https://dblp.org/rec/conf/asian/Shi96>.

## Build

```sh
./mvnw test
```
