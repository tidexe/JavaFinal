package com.library.dto.category;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class CategoryResponse {

    private Long id;
    private String name;
    private String code;
    private Long parentId;
    private Integer sortOrder;
    private List<CategoryResponse> children = new ArrayList<>();
}
