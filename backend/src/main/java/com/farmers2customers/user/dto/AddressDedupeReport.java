package com.farmers2customers.user.dto;

import java.util.List;

/** Result of an address deduplication pass for one customer. */
public record AddressDedupeReport(boolean dryRun, Long userId, int scanned,
                                  int duplicateGroups, int duplicatesRemoved,
                                  int cartReferencesReassigned, List<Group> groups) {

    public record Group(Long keeperId, String keeperSummary, List<Long> removedIds,
                        List<String> removedSummaries, int cartReferences) {}
}
