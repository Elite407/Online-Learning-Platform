package com.olp.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * ADM-027 (FR-A04): Maps a granted AdminPermission to a sub_admin user.
 */
@Entity
@Table(
    name = "user_admin_permissions",
    uniqueConstraints = @UniqueConstraint(name = "uq_user_admin_permission", columnNames = {"user_id", "permission"})
)
public class UserAdminPermission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "permission", nullable = false, length = 80)
    private String permission;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by")
    private User grantedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public UserAdminPermission() {}

    public UserAdminPermission(User user, String permission, User grantedBy) {
        this.user = user;
        this.permission = permission;
        this.grantedBy = grantedBy;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getPermission() { return permission; }
    public void setPermission(String permission) { this.permission = permission; }

    public User getGrantedBy() { return grantedBy; }
    public void setGrantedBy(User grantedBy) { this.grantedBy = grantedBy; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
