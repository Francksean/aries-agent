package org.example.ariesagent.MWS;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/mws")
@Slf4j
public class MWSTestController {

    @Autowired
    MWSTestService MwsAgent;

    @PostMapping("/launch")
    public ResponseEntity<MWSTestResult> launchTest(@RequestBody MWSTestRequestDto dto) {
        MWSTestResult result = MwsAgent.executeTest(dto);
        return ResponseEntity.ok(result);
    }
}
