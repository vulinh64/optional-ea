package lab.ea;

import lombok.Builder;

@Builder
public value record Employee(String name, int age, Address address, String email) {}
