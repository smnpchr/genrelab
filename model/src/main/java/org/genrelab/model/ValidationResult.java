package org.genrelab.model;

import java.util.ArrayList;
import java.util.List;

/** Everything {@link Validator} found, errors and warnings kept apart. */
public record ValidationResult(List<Finding> errors, List<Finding> warnings) {

    public ValidationResult {
        errors = List.copyOf(errors);
        warnings = List.copyOf(warnings);
    }

    public boolean isValid() {
        return errors.isEmpty();
    }

    /** The distinct error codes, sorted -- what tests usually assert on. */
    public List<String> errorCodes() {
        return errors.stream().map(Finding::code).distinct().sorted().toList();
    }

    /** The distinct warning codes, sorted. */
    public List<String> warningCodes() {
        return warnings.stream().map(Finding::code).distinct().sorted().toList();
    }

    public ValidationResult merge(ValidationResult other) {
        var allErrors = new ArrayList<>(errors);
        allErrors.addAll(other.errors);
        var allWarnings = new ArrayList<>(warnings);
        allWarnings.addAll(other.warnings);
        return new ValidationResult(allErrors, allWarnings);
    }

    static final class Collector {
        private final List<Finding> errors = new ArrayList<>();
        private final List<Finding> warnings = new ArrayList<>();

        void error(String code, String path, String message) {
            errors.add(new Finding(code, Severity.ERROR, path, message));
        }

        void warn(String code, String path, String message) {
            warnings.add(new Finding(code, Severity.WARNING, path, message));
        }

        ValidationResult result() {
            return new ValidationResult(errors, warnings);
        }
    }
}
