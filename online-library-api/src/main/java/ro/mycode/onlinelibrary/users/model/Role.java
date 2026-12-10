package ro.mycode.onlinelibrary.users.model;

import java.util.EnumSet;
import java.util.Set;

public enum Role {
    MEMBER(EnumSet.of(Permission.LOAN_CREATE, Permission.LOAN_READ_OWN)),
    LIBRARIAN(EnumSet.of(Permission.BOOK_WRITE, Permission.AUTHOR_WRITE, Permission.LOAN_READ_ALL,
            Permission.LOAN_MANAGE));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = permissions;
    }

    public Set<Permission> getPermissions() {
        return permissions;
    }
}
