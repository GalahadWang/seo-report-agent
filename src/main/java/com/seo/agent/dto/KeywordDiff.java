package com.seo.agent.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class KeywordDiff {

    private List<TrackedKeyword> gained = new ArrayList<>();

    private List<TrackedKeyword> lost = new ArrayList<>();
}
