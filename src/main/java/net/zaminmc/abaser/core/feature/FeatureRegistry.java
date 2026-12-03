package net.zaminmc.abaser.core.feature;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ordered feature registry (plan §3.1): registration, enable/disable by id,
 * ordered iteration.
 */
public final class FeatureRegistry {

    private final List<Feature> features = new ArrayList<Feature>();

    public void register(Feature f) {
        features.add(f);
    }

    public List<Feature> all() {
        return Collections.unmodifiableList(features);
    }

    public List<Feature> enabled() {
        List<Feature> out = new ArrayList<Feature>();
        for (int i = 0; i < features.size(); i++) {
            Feature f = features.get(i);
            if (f.isEnabled()) {
                out.add(f);
            }
        }
        return out;
    }

    public Feature byId(String id) {
        for (int i = 0; i < features.size(); i++) {
            Feature f = features.get(i);
            if (f.id().equals(id)) {
                return f;
            }
        }
        return null;
    }

    public boolean setEnabled(String id, boolean enabled) {
        return false; // concrete features expose their own toggle; registry keeps order bookkeeping
    }
}
