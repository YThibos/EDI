package io.github.ythibos.edi.adapter.gitleaks;

import java.nio.file.Path;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.github.ythibos.edi.domain.publish.PublishFinding;
import io.github.ythibos.edi.domain.publish.PublishRule;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.publish.TextFinding;

@JsonIgnoreProperties(ignoreUnknown = true)
record GitleaksFinding(
        @JsonProperty("RuleID") String rule,
        @JsonProperty("File") String file,
        @JsonProperty("StartLine") int line,
        @JsonProperty("Commit") String commit) {

    PublishFinding asPublishFinding() {
        return PublishFinding.onLine(PublishRule.SECRET, file, line, commit, "gitleaks rule " + rule);
    }

    boolean isTheEndOfAText() {
        return rule.equals(ScannedText.END_OF_TEXT);
    }

    String fileName() {
        return Path.of(file).getFileName().toString();
    }

    TextFinding asTextFinding() {
        return new TextFinding(PublishRule.SECRET, RequestText.placeOf(fileName(), ScannedText.lineInTheText(line)), "gitleaks rule " + rule);
    }

    TextFinding asHandOutFinding(List<StringBatch> batches) {
        StringBatch batch = batches.get(Integer.parseInt(fileName()));
        int string = batch.stringOnLine(ScannedText.lineInTheText(line));
        return new TextFinding(PublishRule.SECRET, batch.file().placeOf(string), "gitleaks rule " + rule);
    }
}
