package com.startup.social.company;

import com.startup.social.account.PersonalData;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.repository.CompanyMembershipRepository;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
class CompanyData implements PersonalData {

    private final CompanyMembershipRepository memberships;

    CompanyData(CompanyMembershipRepository memberships) {
        this.memberships = memberships;
    }

    @Override
    public String name() {
        return "companies";
    }

    @Override
    public Object export(Long userId) {
        return memberships.findAllByUser_Id(userId).stream()
                .map(membership -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("company", membership.getCompany().getName());
                    row.put("department", membership.getDepartment());
                    row.put("title", membership.getEmployeeTitle());
                    row.put("active", membership.isActive());
                    return row;
                })
                .toList();
    }

    @Override
    public void forget(Long userId) {
        for (CompanyMembership membership : memberships.findAllByUser_Id(userId)) {
            membership.setActive(false);
            membership.setDepartment(null);
            membership.setEmployeeTitle(null);
        }
    }
}
