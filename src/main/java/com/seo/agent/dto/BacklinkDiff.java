package com.seo.agent.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class BacklinkDiff {

    private List<BacklinkChange> gained = new ArrayList<>();

    private List<BacklinkChange> lost = new ArrayList<>();
}
