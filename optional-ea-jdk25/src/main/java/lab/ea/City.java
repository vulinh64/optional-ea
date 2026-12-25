package lab.ea;

import lombok.Builder;

@Builder
public record City(String name, String postalCode) {}
