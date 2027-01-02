package io.github.ythibos.edi.application.dispatch;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.DispatchRulesFile;
import io.github.ythibos.edi.adapter.home.MachineProfile;

@Service
public class UrgentRouteQuery {

    private final EdiHome home;
    private final DispatchRulesFile rulesFile;
    private final MachineProfile machine;

    public UrgentRouteQuery(EdiHome home, DispatchRulesFile rulesFile, MachineProfile machine) {
        this.home = home;
        this.rulesFile = rulesFile;
        this.machine = machine;
    }

    public UrgentRouteReport current() {
        boolean named = rulesFile.validatedAgainst(machine.workers().models()).urgentRouteIfNamed().isPresent();
        return new UrgentRouteReport(named, home.dispatchRules().toString());
    }
}
