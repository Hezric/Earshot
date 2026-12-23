package com.hezric.headphonebadge;

import java.util.List;

final class FixtureChecks {
    public static void main(String[] args){
        for(String form:Forms.IDS){
            Devices.Entry first=FixtureDevices.entry(1,"Sample",form,"2026-12-23");
            assert FixtureDevices.samples(first,"single").size()==1;
            List<Devices.Entry> rows=FixtureDevices.samples(first,"multi");
            assert rows.size()==8 && rows.get(0).automatic.equals(form);
            assert rows.stream().allMatch(e->Forms.validAddress(e.address)&&Forms.validForm(e.automatic));
            assert rows.stream().map(e->e.address).distinct().count()==8;
            assert Refresh.connectionLabel(false,"Current",rows.get(1).date).equals("12-22");
            assert Refresh.connectionLabel(false,"Current",rows.get(2).date).equals("12-18");
        }
        System.out.println("Debug fixture checks passed");
    }
}
