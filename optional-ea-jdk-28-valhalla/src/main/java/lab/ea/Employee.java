package lab.ea;

import lombok.Builder;

@Builder
public record Employee(String name, int age, Address address, String email) {}
