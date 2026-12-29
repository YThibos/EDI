package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class AnotherUser {

    private static final Path USERS = Path.of("/etc/passwd");
    private static final Path GROUPS = Path.of("/etc/group");
    private static final int NAME = 0;
    private static final int USER_ID = 2;
    private static final int PRIMARY_GROUP = 3;
    private static final int GROUP_ID = 2;
    private static final int MEMBERS = 3;

    private final int user;
    private final Set<Integer> groups;

    private AnotherUser(int user, Set<Integer> groups) {
        this.user = user;
        this.groups = groups;
    }

    public static Optional<AnotherUser> named(String name) throws IOException {
        if (!Files.isReadable(USERS) || !Files.isReadable(GROUPS)) {
            return Optional.empty();
        }
        Optional<String[]> entry = entryOf(name);
        return entry.isEmpty() ? Optional.empty()
                : Optional.of(new AnotherUser(Integer.parseInt(entry.get()[USER_ID]), groupsOf(name, Integer.parseInt(entry.get()[PRIMARY_GROUP]))));
    }

    public boolean mayRead(Path path) throws IOException {
        return reaches(path) && may(path, PosixFilePermission.OWNER_READ, PosixFilePermission.GROUP_READ, PosixFilePermission.OTHERS_READ);
    }

    public boolean mayWrite(Path path) throws IOException {
        return reaches(path) && may(path, PosixFilePermission.OWNER_WRITE, PosixFilePermission.GROUP_WRITE, PosixFilePermission.OTHERS_WRITE);
    }

    private boolean reaches(Path path) throws IOException {
        for (Path above = path.toRealPath().getParent(); above != null; above = above.getParent()) {
            if (!may(above, PosixFilePermission.OWNER_EXECUTE, PosixFilePermission.GROUP_EXECUTE, PosixFilePermission.OTHERS_EXECUTE)) {
                return false;
            }
        }
        return true;
    }

    private boolean may(Path path, PosixFilePermission asItsOwner, PosixFilePermission inItsGroup, PosixFilePermission asAnyone) throws IOException {
        Map<String, Object> held = Files.readAttributes(path, "unix:uid,gid,permissions", LinkOption.NOFOLLOW_LINKS);
        Set<?> permissions = (Set<?>) held.get("permissions");
        if (held.get("uid").equals(user)) {
            return permissions.contains(asItsOwner);
        }
        return permissions.contains(groups.contains((Integer) held.get("gid")) ? inItsGroup : asAnyone);
    }

    private static Optional<String[]> entryOf(String name) throws IOException {
        try (Stream<String> users = Files.lines(USERS)) {
            return users.map(line -> line.split(":", -1)).filter(fields -> fields[NAME].equals(name)).findFirst();
        }
    }

    private static Set<Integer> groupsOf(String name, int primary) throws IOException {
        try (Stream<String> known = Files.lines(GROUPS)) {
            Stream<Integer> joined = known.map(line -> line.split(":", -1)).filter(fields -> Set.of(fields[MEMBERS].split(",")).contains(name))
                    .map(fields -> Integer.valueOf(fields[GROUP_ID]));
            return Stream.concat(Stream.of(primary), joined).collect(Collectors.toUnmodifiableSet());
        }
    }
}
