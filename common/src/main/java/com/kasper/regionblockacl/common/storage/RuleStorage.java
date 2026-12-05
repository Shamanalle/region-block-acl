package com.kasper.regionblockacl.common.storage;

import com.kasper.regionblockacl.common.model.BlockCoord;
import com.kasper.regionblockacl.common.model.BlockRule;
import java.io.IOException;
import java.util.Collection;
import java.util.List;

/**
 * Persistence contract for loading and storing {@link BlockRule} records and their per-block whitelists.
 */
public interface RuleStorage extends AutoCloseable {

    void init() throws IOException;

    List<BlockRule> loadAll() throws IOException;

    void saveRule(BlockRule rule) throws IOException;

    void deleteRule(BlockCoord coord) throws IOException;

    void deleteRegion(String world, String regionId) throws IOException;

    void saveAll(Collection<BlockRule> rules) throws IOException;

    @Override
    void close() throws IOException;
}
