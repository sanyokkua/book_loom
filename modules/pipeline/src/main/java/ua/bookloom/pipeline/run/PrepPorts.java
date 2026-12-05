package ua.bookloom.pipeline.run;

import com.google.inject.Inject;
import java.util.Objects;
import ua.bookloom.api.pipeline.NamesPass;
import ua.bookloom.api.pipeline.SetupAssistant;

/**
 * The services a run's Prepare stage asks the model through when the request turns the model's preparation on.
 *
 * @param setup the setup assistant whose brief suggestion and narrator re-check the brief step uses
 * @param names the names pass the names step runs as it is
 */
public record PrepPorts(SetupAssistant setup, NamesPass names) {

    /** Rejects a missing service. */
    @Inject
    public PrepPorts {
        Objects.requireNonNull(setup, "setup");
        Objects.requireNonNull(names, "names");
    }
}
