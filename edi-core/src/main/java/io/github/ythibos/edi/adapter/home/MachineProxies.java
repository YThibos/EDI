package io.github.ythibos.edi.adapter.home;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.validation.ProxySettings;

@Component
public class MachineProxies {

    private final MachineProfile profile;
    private final Map<String, String> environment;

    @Autowired
    public MachineProxies(MachineProfile profile) {
        this(profile, System.getenv());
    }

    public MachineProxies(MachineProfile profile, Map<String, String> environment) {
        this.profile = profile;
        this.environment = Map.copyOf(environment);
    }

    public ProxySettings current() {
        return profile.proxy().orElseGet(() -> new ProxySettings(environment));
    }
}
