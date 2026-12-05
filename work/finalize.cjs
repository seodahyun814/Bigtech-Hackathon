const fs=require('fs');
let p='static/js/api.js',s=fs.readFileSync(p,'utf8').replace("import {mockScenarios} from './mock-data.js'", "import {makeMockResult} from './mock-data.js'").replace('mockScenarios[scenario]||mockScenarios.normal','makeMockResult(payload,scenario)');fs.writeFileSync(p,s);
p='static/js/input.js';s=fs.readFileSync(p,'utf8').replace("const form=$('#case-form')", "sessionStorage.removeItem('fraud_case');sessionStorage.removeItem('fraud_evidence');\nconst form=$('#case-form')");fs.writeFileSync(p,s);
p='static/result.html';s=fs.readFileSync(p,'utf8').replace('<span class="nav-note">3 / 3 분석 결과</span>','<a class="btn btn-secondary" href="/input">새 분석 시작</a>');fs.writeFileSync(p,s);
p='static/js/result.js';s=fs.readFileSync(p,'utf8').replace("if(!saved){root.innerHTML", "if(!saved){root.innerHTML").replace("'송금 방식\\n[직접 입력해 주세요]'", "'송금 방식\\n[미입력: 직접 입력해 주세요]'");fs.writeFileSync(p,s);
