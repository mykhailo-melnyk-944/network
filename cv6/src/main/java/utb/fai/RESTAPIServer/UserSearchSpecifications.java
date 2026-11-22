package utb.fai.RESTAPIServer;

import org.springframework.data.jpa.domain.Specification;

final class UserSearchSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private UserSearchSpecifications() {}

    static Specification<MyUser> matching(String name, String email, String phoneNumber) {
        return Specification.where(containsIgnoringCase("name", name))
                .and(containsIgnoringCase("email", email))
                .and(contains("phoneNumber", phoneNumber));
    }

    private static Specification<MyUser> containsIgnoringCase(String attribute, String value) {
        if (isMissing(value)) {
            return null;
        }
        String pattern = toLikePattern(value.toLowerCase());
        return (root, query, builder) ->
                builder.like(builder.lower(root.get(attribute)), pattern, LIKE_ESCAPE);
    }

    private static Specification<MyUser> contains(String attribute, String value) {
        if (isMissing(value)) {
            return null;
        }
        String pattern = toLikePattern(value);
        return (root, query, builder) -> builder.like(root.get(attribute), pattern, LIKE_ESCAPE);
    }

    private static boolean isMissing(String value) {
        return value == null || value.isEmpty();
    }

    private static String toLikePattern(String value) {
        String escaped = value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
