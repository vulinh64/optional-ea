package lab.ea;

import lombok.Builder;

@Builder
public value record Address(String line1, String line2, City city) {}
