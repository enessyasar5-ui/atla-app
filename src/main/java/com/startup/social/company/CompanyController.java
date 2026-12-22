package com.startup.social.company;

import com.startup.social.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Yönetici uçları /api/admin/** altında: yalnızca ROLE_ADMIN (SecurityConfig). */
@RestController
class CompanyController {

    record JoinRequest(String code) {
    }

    record CompanyRequest(String name) {
    }

    record InviteRequest(Integer maxUses, Integer validDays) {
    }

    private final Companies companies;
    private final UserService users;

    CompanyController(Companies companies, UserService users) {
        this.companies = companies;
        this.users = users;
    }

    @PostMapping("/api/company/join")
    ResponseEntity<Companies.CompanyView> join(@RequestBody JoinRequest request) {
        return ResponseEntity.ok(companies.join(users.getCurrentUser(), request.code()));
    }

    @GetMapping("/api/admin/companies")
    ResponseEntity<List<Companies.CompanyView>> list() {
        return ResponseEntity.ok(companies.list());
    }

    @PostMapping("/api/admin/companies")
    ResponseEntity<Companies.CompanyView> create(@RequestBody CompanyRequest request) {
        return ResponseEntity.ok(companies.create(request.name()));
    }

    @PostMapping("/api/admin/companies/{id}/invites")
    ResponseEntity<Companies.InviteView> invite(@PathVariable Long id, @RequestBody InviteRequest request) {
        return ResponseEntity.ok(companies.invite(id, request.maxUses(), request.validDays()));
    }

    @GetMapping("/api/admin/companies/{id}/invites")
    ResponseEntity<List<Companies.InviteView>> invites(@PathVariable Long id) {
        return ResponseEntity.ok(companies.invites(id));
    }

    @DeleteMapping("/api/admin/company-invites/{id}")
    ResponseEntity<Companies.InviteView> revoke(@PathVariable Long id) {
        return ResponseEntity.ok(companies.revoke(id));
    }

    @GetMapping("/api/admin/companies/{id}/members")
    ResponseEntity<List<Companies.MemberView>> members(@PathVariable Long id) {
        return ResponseEntity.ok(companies.members(id));
    }

    @DeleteMapping("/api/admin/companies/{id}/members/{userId}")
    ResponseEntity<Void> remove(@PathVariable Long id, @PathVariable Long userId) {
        companies.remove(id, userId);
        return ResponseEntity.noContent().build();
    }
}
