package io.github.ythibos.edi.behaviour.decisions.http;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.github.ythibos.edi.behaviour.decisions.steps.Scene;

public class PlayedOverHttp {

    private final Scene scene;
    private final EdiOverHttp edi = new EdiOverHttp();

    public PlayedOverHttp(Scene scene) {
        this.scene = scene;
    }

    @Before
    public void ediStarts() throws Exception {
        edi.starts();
        scene.isPlayedBy(edi);
    }

    @After
    public void ediLeavesNothingBehind() throws Exception {
        edi.leavesNothingBehind();
    }
}
