package net.mezzdev.bakedsuffixarray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Immutable suffix-array index for corpora that can be built once and queried many times.
 * <p>
 * Keys are indexed as exact Java {@link String} substrings over UTF-16 code units. Results are de-duplicated by object
 * identity, so the same value object indexed under multiple keys is returned once, while equal but distinct value
 * objects are returned separately.
 * <p>
 * The core index is based on suffix arrays as introduced by Manber and Myers. Its multi-key layout is related to
 * generalized suffix arrays for multiple strings as described by Shi: keys are concatenated with separator symbols, then
 * matching suffix positions are mapped back to the values associated with their original keys.
 *
 * @param <T> the value type stored in the index
 * @see <a href="https://doi.org/10.1137/0222058">Udi Manber and Gene Myers, "Suffix Arrays: A New Method for On-Line
 * String Searches"</a>
 * @see <a href="https://dblp.org/rec/conf/asian/Shi96">Fei Shi, "Suffix Arrays for Multiple Strings: A Method for
 * On-Line Multiple String Searches"</a>
 */
public final class BakedSuffixArrayIndex<T> {
	private final int[] text;
	private final int[] suffixArray;
	private final int[] valueIndexByTextPosition;
	private final Object[] values;

	private BakedSuffixArrayIndex(int[] text, int[] suffixArray, int[] valueIndexByTextPosition, Object[] values) {
		this.text = text;
		this.suffixArray = suffixArray;
		this.valueIndexByTextPosition = valueIndexByTextPosition;
		this.values = values;
	}

	/**
	 * Creates a new builder for a baked suffix-array index.
	 *
	 * @param <T> the value type stored in the index
	 * @return a new builder
	 */
	public static <T> Builder<T> builder() {
		return new Builder<>();
	}

	/**
	 * Finds values whose indexed keys contain {@code token}, passing non-empty results to {@code resultsConsumer}.
	 * Empty tokens do not match anything.
	 *
	 * @param token           the exact substring to search for
	 * @param resultsConsumer receives a fresh result collection when matches exist
	 * @throws NullPointerException if {@code token} or {@code resultsConsumer} is null
	 */
	public void getSearchResults(String token, Consumer<Collection<T>> resultsConsumer) {
		Objects.requireNonNull(token, "token");
		Objects.requireNonNull(resultsConsumer, "resultsConsumer");

		Collection<T> results = getSearchResultsInternal(token);
		if (!results.isEmpty()) {
			resultsConsumer.accept(results);
		}
	}

	/**
	 * Finds values whose indexed keys contain {@code token}. Empty tokens do not match anything.
	 *
	 * @param token the exact substring to search for
	 * @return a fresh collection containing matched values, de-duplicated by identity
	 * @throws NullPointerException if {@code token} is null
	 */
	public Collection<T> getSearchResults(String token) {
		Objects.requireNonNull(token, "token");
		return getSearchResultsInternal(token);
	}

	/**
	 * Returns all indexed values, de-duplicated by identity.
	 *
	 * @return a fresh collection containing all indexed values
	 */
	public Collection<T> getAllElements() {
		if (values.length == 0) {
			return Collections.emptySet();
		}

		Set<T> results = newIdentitySet();
		for (Object value : values) {
			results.add(value(value));
		}
		return results;
	}

	private Collection<T> getSearchResultsInternal(String token) {
		if (token.isEmpty() || suffixArray.length == 0) {
			return Collections.emptySet();
		}

		int lowerBound = lowerBound(token);
		int upperBound = upperBound(token, lowerBound);
		if (lowerBound == upperBound) {
			return Collections.emptySet();
		}

		Set<T> results = newIdentitySet();
		for (int i = lowerBound; i < upperBound; i++) {
			int valueIndex = valueIndexByTextPosition[suffixArray[i]];
			if (valueIndex >= 0) {
				results.add(valueAt(valueIndex));
			}
		}
		return results.isEmpty() ? Collections.emptySet() : results;
	}

	private int lowerBound(String token) {
		int low = 0;
		int high = suffixArray.length;
		while (low < high) {
			int middle = (low + high) >>> 1;
			if (compareSuffixToToken(suffixArray[middle], token) < 0) {
				low = middle + 1;
			} else {
				high = middle;
			}
		}
		return low;
	}

	private int upperBound(String token, int lowerBound) {
		int low = lowerBound;
		int high = suffixArray.length;
		while (low < high) {
			int middle = (low + high) >>> 1;
			if (compareSuffixToToken(suffixArray[middle], token) <= 0) {
				low = middle + 1;
			} else {
				high = middle;
			}
		}
		return low;
	}

	private int compareSuffixToToken(int textPosition, String token) {
		for (int i = 0; i < token.length(); i++) {
			int textSymbol = textPosition + i < text.length ? text[textPosition + i] : 0;
			int tokenSymbol = token.charAt(i) + 1;
			if (textSymbol != tokenSymbol) {
				return Integer.compare(textSymbol, tokenSymbol);
			}
		}
		return 0;
	}

	private T valueAt(int index) {
		return value(values[index]);
	}

	@SuppressWarnings("unchecked")
	private static <T> T value(Object value) {
		return (T) value;
	}

	private static <T> Set<T> newIdentitySet() {
		return Collections.newSetFromMap(new IdentityHashMap<>());
	}

	/**
	 * Builder for a {@link BakedSuffixArrayIndex}.
	 *
	 * @param <T> the value type stored in the index
	 */
	public static final class Builder<T> {
		private final List<String> keys = new ArrayList<>();
		private final List<T> values = new ArrayList<>();

		private Builder() {
		}

		/**
		 * Adds a key/value pair to the baked index being built.
		 *
		 * @param key   the key whose substrings should match {@code value}
		 * @param value the value to return for substring matches in {@code key}
		 * @return this builder
		 * @throws NullPointerException if {@code key} or {@code value} is null
		 */
		public Builder<T> put(String key, T value) {
			Objects.requireNonNull(key, "key");
			Objects.requireNonNull(value, "value");
			keys.add(key);
			values.add(value);
			return this;
		}

		/**
		 * Builds an immutable suffix-array index.
		 *
		 * @return the baked index
		 */
		public BakedSuffixArrayIndex<T> build() {
			int textLength = 0;
			for (String key : keys) {
				textLength = Math.addExact(textLength, key.length() + 1);
			}

			int[] text = new int[textLength];
			int[] valueIndexByTextPosition = new int[textLength];
			Arrays.fill(valueIndexByTextPosition, -1);

			int textPosition = 0;
			for (int valueIndex = 0; valueIndex < keys.size(); valueIndex++) {
				String key = keys.get(valueIndex);
				for (int i = 0; i < key.length(); i++) {
					text[textPosition] = key.charAt(i) + 1;
					valueIndexByTextPosition[textPosition] = valueIndex;
					textPosition++;
				}
				text[textPosition] = 0;
				textPosition++;
			}

			int[] suffixArray = buildSuffixArray(text);
			return new BakedSuffixArrayIndex<>(text, suffixArray, valueIndexByTextPosition, values.toArray());
		}
	}

	private static int[] buildSuffixArray(int[] text) {
		int length = text.length;
		int[] suffixArray = new int[length];
		for (int i = 0; i < length; i++) {
			suffixArray[i] = i;
		}
		if (length <= 1) {
			return suffixArray;
		}

		int[] sorted = new int[length];
		int[] rank = new int[length];
		int[] nextRank = new int[length];
		int[] counts = new int[Math.max(Character.MAX_VALUE + 3, length + 1)];

		int maxRank = Character.MAX_VALUE + 2;
		for (int i = 0; i < length; i++) {
			rank[i] = text[i] + 1;
		}

		sortByRank(suffixArray, sorted, rank, 0, maxRank, counts);
		int[] swap = suffixArray;
		suffixArray = sorted;
		sorted = swap;

		int classes = assignInitialRanks(suffixArray, rank, nextRank);
		swap = rank;
		rank = nextRank;
		nextRank = swap;

		for (int offset = 1; offset < length && classes < length; offset <<= 1) {
			sortByRank(suffixArray, sorted, rank, offset, classes, counts);
			sortByRank(sorted, suffixArray, rank, 0, classes, counts);

			classes = assignPairRanks(suffixArray, rank, nextRank, offset);
			swap = rank;
			rank = nextRank;
			nextRank = swap;
		}

		return suffixArray;
	}

	private static int assignInitialRanks(int[] suffixArray, int[] rank, int[] nextRank) {
		int classes = 1;
		nextRank[suffixArray[0]] = classes;
		for (int i = 1; i < suffixArray.length; i++) {
			if (rank[suffixArray[i - 1]] != rank[suffixArray[i]]) {
				classes++;
			}
			nextRank[suffixArray[i]] = classes;
		}
		return classes;
	}

	private static int assignPairRanks(int[] suffixArray, int[] rank, int[] nextRank, int offset) {
		int classes = 1;
		nextRank[suffixArray[0]] = classes;
		for (int i = 1; i < suffixArray.length; i++) {
			int previous = suffixArray[i - 1];
			int current = suffixArray[i];
			if (rank[previous] != rank[current] ||
					rankAt(rank, previous + offset) != rankAt(rank, current + offset)) {
				classes++;
			}
			nextRank[current] = classes;
		}
		return classes;
	}

	private static void sortByRank(
			int[] input,
			int[] output,
			int[] rank,
			int offset,
			int maxRank,
			int[] counts
	) {
		Arrays.fill(counts, 0, maxRank + 1, 0);
		for (int suffix : input) {
			counts[rankAt(rank, suffix + offset)]++;
		}

		int total = 0;
		for (int i = 0; i <= maxRank; i++) {
			int count = counts[i];
			counts[i] = total;
			total += count;
		}

		for (int suffix : input) {
			output[counts[rankAt(rank, suffix + offset)]++] = suffix;
		}
	}

	private static int rankAt(int[] rank, int index) {
		if (index >= rank.length) {
			return 0;
		}
		return rank[index];
	}
}
