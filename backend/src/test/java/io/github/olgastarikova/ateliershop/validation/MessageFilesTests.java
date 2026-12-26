package io.github.olgastarikova.ateliershop.validation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.olgastarikova.ateliershop.exception.ErrorMessage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;

/** Every text the code refers to is in both files, and nothing else is there. */
class MessageFilesTests {

    private static final String BASE_PACKAGE = "io.github.olgastarikova.ateliershop";
    private static final String STANDARD = "jakarta.validation.constraints.";
    private static final String FRAMEWORK = "error.framework.";
    private static final Pattern ARGUMENT = Pattern.compile("\\{\\d}");
    /** The Russian text also names the language, "английский (en)"; the English one does not. */
    private static final Set<String> WITH_LANGUAGE_NAME = Set.of(
            ErrorMessage.PRODUCT_TRANSLATION_REQUIRED.key(),
            SupportedTranslationsValidator.DEFAULT_REQUIRED);

    private static Properties english;
    private static Properties russian;
    private static Set<String> annotationKeys;

    @BeforeAll
    static void load() throws Exception {
        english = read("/messages.properties");
        russian = read("/messages_ru.properties");
        annotationKeys = annotationKeys();
    }

    @Test
    void bothFilesHaveExactlyTheTextsTheCodeUses() {
        Set<String> used = Stream.of(
                        Arrays.stream(ErrorMessage.values()).map(ErrorMessage::key),
                        annotationKeys.stream().filter(key -> !key.startsWith(STANDARD)),
                        Stream.of(SupportedTranslationsValidator.UNSUPPORTED,
                                SupportedTranslationsValidator.NULL_VALUE,
                                SupportedTranslationsValidator.DEFAULT_REQUIRED))
                .flatMap(keys -> keys)
                .collect(Collectors.toSet());

        assertThat(english.stringPropertyNames()).containsExactlyInAnyOrderElementsOf(used);
        assertThat(russian.stringPropertyNames().stream()
                .filter(key -> !key.startsWith(STANDARD) && !key.startsWith(FRAMEWORK)))
                .containsExactlyInAnyOrderElementsOf(used);
        assertThat(english.values()).allSatisfy(text -> assertThat((String) text).isNotBlank());
        assertThat(russian.values()).allSatisfy(text -> assertThat((String) text).isNotBlank());
    }

    @Test
    void standardConstraintsOfRequestsHaveRussianTexts() {
        List<String> standard = annotationKeys.stream()
                .filter(key -> key.startsWith(STANDARD)).toList();

        assertThat(standard).contains(STANDARD + "NotNull.message");
        assertThat(russian.stringPropertyNames()).containsAll(standard);
    }

    @Test
    void argumentsAreTheSameInBothLanguagesAndAreInserted() {
        for (String key : english.stringPropertyNames()) {
            Set<String> expected = arguments(english.getProperty(key));
            if (WITH_LANGUAGE_NAME.contains(key)) {
                expected.add("{1}");
            }
            assertThat(arguments(russian.getProperty(key))).as(key).isEqualTo(expected);
            assertFormatted(key, english.getProperty(key));
            assertFormatted(key, russian.getProperty(key));
        }
    }

    /** In a text with arguments MessageFormat takes a single apostrophe for a quote. */
    private static void assertFormatted(String key, String text) {
        Set<String> arguments = arguments(text);
        if (arguments.isEmpty()) {
            assertThat(text).as(key).doesNotContain("''");
            return;
        }
        String formatted = new MessageFormat(text, Locale.ROOT)
                .format(new Object[] {"first", "second"});
        assertThat(formatted).as(key).contains("first").doesNotContain("{", "''");
        if (arguments.contains("{1}")) {
            assertThat(formatted).as(key).contains("second");
        }
        assertThat(text.chars().filter(c -> c == '\'').count()).as(key)
                .isEqualTo(2 * formatted.chars().filter(c -> c == '\'').count());
    }

    private static Set<String> arguments(String text) {
        return ARGUMENT.matcher(text).results().map(result -> result.group())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /** Message keys of the constraints on request DTOs, and the defaults of our own ones. */
    private static Set<String> annotationKeys() throws Exception {
        Set<String> keys = new TreeSet<>();
        for (Class<?> dto : classesIn(BASE_PACKAGE + ".dto")) {
            List<AnnotatedElement> elements = new ArrayList<>(List.of(dto));
            elements.addAll(List.of(dto.getDeclaredFields()));
            elements.addAll(List.of(dto.getDeclaredMethods()));
            for (AnnotatedElement element : elements) {
                for (Annotation annotation : element.getDeclaredAnnotations()) {
                    addKey(keys, annotation, element);
                }
            }
        }
        for (Class<?> type : classesIn(BASE_PACKAGE + ".validation")) {
            if (type.isAnnotation()) {
                keys.add(key((String) type.getMethod("message").getDefaultValue(), type));
            }
        }
        return keys;
    }

    private static void addKey(Set<String> keys, Annotation annotation, AnnotatedElement element)
            throws Exception {
        Class<? extends Annotation> type = annotation.annotationType();
        if (!type.isAnnotationPresent(jakarta.validation.Constraint.class)) {
            return;
        }
        Method message = type.getMethod("message");
        String text = (String) message.invoke(annotation);
        keys.add(key(text, element));
        if (annotation instanceof jakarta.validation.constraints.Size size && size.min() > 0) {
            // the common Russian text names the maximum only
            assertThat(text).as("%s", element).isNotEqualTo(message.getDefaultValue());
        }
    }

    private static String key(String message, Object where) {
        assertThat(message).as("%s: a key, not a text", where).matches("\\{[\\w.-]+}");
        return message.substring(1, message.length() - 1);
    }

    private static List<Class<?>> classesIn(String packageName) throws ClassNotFoundException {
        var scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return true;
            }
        };
        scanner.addIncludeFilter((reader, factory) -> true);
        List<Class<?>> classes = new ArrayList<>();
        for (var definition : scanner.findCandidateComponents(packageName)) {
            classes.add(Class.forName(definition.getBeanClassName()));
        }
        return classes;
    }

    private static Properties read(String file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = new InputStreamReader(
                MessageFilesTests.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
