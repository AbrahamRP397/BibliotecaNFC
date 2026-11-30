package mx.edu.utez.libronfc.controller;

import mx.edu.utez.libronfc.dto.StaffCreateInput;
import mx.edu.utez.libronfc.dto.StaffDto;
import mx.edu.utez.libronfc.dto.StaffUpdateInput;
import mx.edu.utez.libronfc.service.StaffService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/staff")
public class StaffController {
    private final StaffService staff;
    public StaffController(StaffService staff) { this.staff = staff; }

    @GetMapping public List<StaffDto> list() { return staff.list(); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public StaffDto create(@RequestBody StaffCreateInput input) { return staff.create(input); }
    @PutMapping("/{username}") public StaffDto update(@PathVariable String username, @RequestBody StaffUpdateInput input) { return staff.update(username, input); }
}
