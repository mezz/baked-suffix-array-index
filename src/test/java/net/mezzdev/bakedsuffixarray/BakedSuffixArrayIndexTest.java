package net.mezzdev.bakedsuffixarray;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class BakedSuffixArrayIndexTest {
	@Test
	public void emptyIndexReturnsNoResults() {
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.builder().build();

		assertTrue(index.getSearchResults("anything").isEmpty());
		assertTrue(index.getAllElements().isEmpty());
	}

	@Test
	public void emptyQueryReturnsNoResultsAndDoesNotCallConsumer() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("alpha", value)
				.build();
		AtomicInteger calls = new AtomicInteger();

		index.getSearchResults("", results -> calls.incrementAndGet());

		assertTrue(index.getSearchResults("").isEmpty());
		assertEquals(0, calls.get());
	}

	@Test
	public void findsOneTwoAndThreeCharacterQueries() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("abcd", value)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("a"), value);
		assertContainsExactlyByIdentity(index.getSearchResults("bc"), value);
		assertContainsExactlyByIdentity(index.getSearchResults("bcd"), value);
	}

	@Test
	public void findsLongerSubstringQueries() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("alpha beta gamma", value)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("beta gam"), value);
		assertTrue(index.getSearchResults("beta delta").isEmpty());
	}

	@Test
	public void containsEverySubstringFromIndexedKeys() {
		Object cacao = new Object();
		Object bookkeeper = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("cacao", cacao)
				.put("bookkeeper", bookkeeper)
				.build();

		for (String substring : substrings("cacao")) {
			assertContainsByIdentity(index.getSearchResults(substring), cacao);
		}
		for (String substring : substrings("bookkeeper")) {
			assertContainsByIdentity(index.getSearchResults(substring), bookkeeper);
		}
	}

	@Test
	public void returnsNoFalsePositives() {
		Object cacao = new Object();
		Object bookkeeper = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("cacao", cacao)
				.put("bookkeeper", bookkeeper)
				.build();

		assertTrue(index.getSearchResults("caco").isEmpty());
		assertTrue(index.getSearchResults("boke").isEmpty());
		assertTrue(index.getSearchResults("keeperc").isEmpty());
	}

	@Test
	public void doesNotMatchAcrossKeyBoundaries() {
		Object first = new Object();
		Object second = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("abc", first)
				.put("def", second)
				.build();

		assertTrue(index.getSearchResults("cd").isEmpty());
		assertContainsExactlyByIdentity(index.getSearchResults("abc"), first);
		assertContainsExactlyByIdentity(index.getSearchResults("def"), second);
	}

	@Test
	public void returnsOneResultWhenTokenOccursMultipleTimesInOneKey() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("banana", value)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("ana"), value);
	}

	@Test
	public void supportsRepeatedKeysWithDifferentValues() {
		Object first = new Object();
		Object second = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("cacao", first)
				.put("cacao", second)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("cao"), first, second);
	}

	@Test
	public void returnsSameValueIdentityOnceWhenIndexedUnderMultipleKeys() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("alpha", value)
				.put("alphabet", value)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("alpha"), value);
	}

	@Test
	public void returnsDifferentEqualValuesSeparately() {
		String first = new String("value");
		String second = new String("value");
		BakedSuffixArrayIndex<String> index = BakedSuffixArrayIndex.<String>builder()
				.put("same-key", first)
				.put("same-key", second)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("same"), first, second);
	}

	@Test
	public void returnsAllIndexedValuesByIdentity() {
		Object first = new Object();
		Object second = new Object();
		Object repeated = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("alpha", first)
				.put("beta", second)
				.put("gamma", repeated)
				.put("delta", repeated)
				.build();

		assertContainsExactlyByIdentity(index.getAllElements(), first, second, repeated);
	}

	@Test
	public void searchConsumerReceivesNonEmptyResults() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("alpha", value)
				.build();
		AtomicInteger calls = new AtomicInteger();

		index.getSearchResults("alp", results -> {
			calls.incrementAndGet();
			assertContainsExactlyByIdentity(results, value);
		});

		assertEquals(1, calls.get());
	}

	@Test
	public void searchIsCaseSensitive() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("Alpha", value)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("Al"), value);
		assertTrue(index.getSearchResults("al").isEmpty());
	}

	@Test
	public void supportsUnicodeBmpCharacters() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("cafe\u00e9\u03a9\u6c34", value)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("\u00e9\u03a9"), value);
		assertContainsExactlyByIdentity(index.getSearchResults("\u03a9\u6c34"), value);
		assertTrue(index.getSearchResults("e\u03a9").isEmpty());
	}

	@Test
	public void supportsQueriesNearCharacterMaxValue() {
		Object value = new Object();
		String key = "a" + '\ufffe' + '\uffff' + "z";
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put(key, value)
				.build();

		assertContainsExactlyByIdentity(index.getSearchResults("\ufffe\uffff"), value);
		assertContainsExactlyByIdentity(index.getSearchResults("\uffffz"), value);
		assertTrue(index.getSearchResults("\uffffx").isEmpty());
	}

	@Test
	public void emptyKeysAreIncludedInAllElementsButHaveNoSearchableSubstrings() {
		Object value = new Object();
		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("", value)
				.build();

		assertTrue(index.getSearchResults("a").isEmpty());
		assertTrue(index.getSearchResults("").isEmpty());
		assertContainsExactlyByIdentity(index.getAllElements(), value);
	}

	@Test
	public void rejectsNullInputs() {
		BakedSuffixArrayIndex.Builder<Object> builder = BakedSuffixArrayIndex.builder();
		assertThrows(NullPointerException.class, () -> builder.put(null, new Object()));
		assertThrows(NullPointerException.class, () -> builder.put("alpha", null));

		BakedSuffixArrayIndex<Object> index = BakedSuffixArrayIndex.<Object>builder()
				.put("alpha", new Object())
				.build();

		assertThrows(NullPointerException.class, () -> index.getSearchResults(null));
		assertThrows(NullPointerException.class, () -> index.getSearchResults(null, results -> {
		}));
		assertThrows(NullPointerException.class, () -> index.getSearchResults("alpha", null));
	}

	private static Set<String> substrings(String str) {
		Set<String> substrings = new HashSet<>();
		for (int start = 0; start < str.length(); start++) {
			for (int end = start + 1; end <= str.length(); end++) {
				substrings.add(str.substring(start, end));
			}
		}
		return substrings;
	}

	@SafeVarargs
	private static <T> void assertContainsExactlyByIdentity(Collection<T> actual, T... expected) {
		assertEquals(expected.length, actual.size());
		for (T expectedValue : expected) {
			assertContainsByIdentity(actual, expectedValue);
		}
	}

	private static <T> void assertContainsByIdentity(Collection<T> actual, T expectedValue) {
		assertTrue(actual.stream().anyMatch(actualValue -> actualValue == expectedValue));
	}
}
