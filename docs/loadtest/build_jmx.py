"""Generate a JMeter 5.6 test plan for the campus ticket platform.

Output: docs/loadtest/campus-load-test.jmx
Run:
  jmeter -n -t docs/loadtest/campus-load-test.jmx \
         -l docs/loadtest/results.jtl -e -o docs/loadtest/report
"""
from pathlib import Path
from xml.sax.saxutils import escape

OUT = Path(__file__).resolve().parent / "campus-load-test.jmx"


def prop(name, value):
    return f'<stringProp name="{name}">{escape(str(value))}</stringProp>'


def bool_prop(name, value):
    return f'<boolProp name="{name}">{str(value).lower()}</boolProp>'


def int_prop(name, value):
    return f'<intProp name="{name}">{value}</intProp>'


def http_sampler(name, path, method, port, body=None, headers=None, children=""):
    args = ""
    if body is not None:
        args = (
            '<elementProp name="HTTPsampler.Arguments" elementType="Arguments" '
            'guiclass="HTTPArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true">'
            '<collectionProp name="Arguments.arguments">'
            '<elementProp name="" elementType="HTTPArgument">'
            '<boolProp name="HTTPArgument.always_encode">false</boolProp>'
            f'<stringProp name="Argument.value">{escape(body)}</stringProp>'
            '<stringProp name="Argument.metadata">=</stringProp>'
            '</elementProp></collectionProp></elementProp>'
            '<boolProp name="HTTPSampler.postBodyRaw">true</boolProp>'
        )
    else:
        args = (
            '<elementProp name="HTTPsampler.Arguments" elementType="Arguments" '
            'guiclass="HTTPArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true">'
            '<collectionProp name="Arguments.arguments"/></elementProp>'
        )
    header_xml = ""
    if headers:
        header_xml = (
            '<HeaderManager guiclass="HeaderPanel" testclass="HeaderManager" testname="HTTP Header Manager" enabled="true">'
            '<collectionProp name="HeaderManager.headers">'
            + "".join(
                f'<elementProp name="" elementType="Header"><stringProp name="Header.name">{escape(k)}</stringProp>'
                f'<stringProp name="Header.value">{escape(v)}</stringProp></elementProp>'
                for k, v in headers.items()
            )
            + "</collectionProp></HeaderManager><hashTree/>"
        )
    return (
        f'<HTTPSamplerProxy guiclass="HttpTestSampleGui" testclass="HTTPSamplerProxy" testname="{name}" enabled="true">'
        f"{args}"
        f"{prop('HTTPSampler.domain', '')}{prop('HTTPSampler.port', port)}"
        f"{prop('HTTPSampler.protocol', 'http')}{prop('HTTPSampler.contentEncoding', 'UTF-8')}"
        f"{prop('HTTPSampler.path', path)}{prop('HTTPSampler.method', method)}"
        f"{bool_prop('HTTPSampler.follow_redirects', True)}{bool_prop('HTTPSampler.auto_redirects', False)}"
        f"{bool_prop('HTTPSampler.use_keepalive', True)}{bool_prop('HTTPSampler.DO_MULTIPART_POST', False)}"
        f"{prop('HTTPSampler.embedded_url_re', '')}{prop('HTTPSampler.connect_timeout', 5000)}"
        f"{prop('HTTPSampler.response_timeout', 20000)}"
        f"</HTTPSamplerProxy>"
        f"<hashTree>{children}{header_xml}</hashTree>"
    )


def thread_group(name, threads, ramp, loops):
    return (
        f'<ThreadGroup guiclass="ThreadGroupGui" testclass="ThreadGroup" testname="{name}" enabled="true">'
        f"{prop('ThreadGroup.on_sample_error', 'continue')}"
        '<elementProp name="ThreadGroup.main_controller" elementType="LoopController" '
        'guiclass="LoopControlPanel" testclass="LoopController" testname="Loop Controller" enabled="true">'
        f"{bool_prop('LoopController.continue_forever', False)}{prop('LoopController.loops', loops)}"
        "</elementProp>"
        f"{prop('ThreadGroup.num_threads', threads)}{prop('ThreadGroup.ramp_time', ramp)}"
        f"{bool_prop('ThreadGroup.scheduler', False)}{prop('ThreadGroup.duration', '')}"
        f"{prop('ThreadGroup.delay', '')}{bool_prop('ThreadGroup.same_user_on_next_iteration', True)}"
        "</ThreadGroup><hashTree>"
    )


def json_extractor():
    return (
        '<JSONPostProcessor guiclass="JSONPostProcessorGui" testclass="JSONPostProcessor" '
        'testname="Extract token" enabled="true">'
        f"{prop('JSONPostProcessor.referenceNames', 'token')}"
        f"{prop('JSONPostProcessor.jsonPathExprs', '$.data.token')}"
        f"{prop('JSONPostProcessor.match_numbers', 1)}"
        f"{prop('JSONPostProcessor.defaultValues', 'NOT_FOUND')}"
        "</JSONPostProcessor><hashTree/>"
    )


def code_assertion():
    return (
        '<ResponseAssertion guiclass="AssertionGui" testclass="ResponseAssertion" '
        'testname="Business code = 0" enabled="true">'
        '<collectionProp name="Asserion.test_strings"><stringProp name="1">"code":0</stringProp></collectionProp>'
        f"{prop('Assertion.custom_message', '')}"
        f"{prop('Assertion.test_field', 'Assertion.response_data')}"
        f"{bool_prop('Assertion.assume_success', False)}{int_prop('Assertion.test_type', 16)}"
        "</ResponseAssertion><hashTree/>"
    )


def test_plan():
    login = http_sampler(
        "login",
        "/api/user/login/wx",
        "POST",
        8080,
        body='{"code":"perf-${__threadNum}-${__time()}","nickname":"压测用户"}',
        headers={"Content-Type": "application/json"},
        children=json_extractor() + code_assertion(),
    )
    enroll = http_sampler(
        "enroll",
        "/api/order/enroll",
        "POST",
        8080,
        body='{"activityId":1}',
        headers={"Authorization": "Bearer ${token}", "Content-Type": "application/json"},
        children=code_assertion(),
    )
    detail_direct = http_sampler("detail-direct", "/api/activity/detail/1", "GET", 8082)
    detail_gateway = http_sampler("detail-gateway", "/api/activity/detail/1", "GET", 8080)

    xml = f'''<?xml version="1.0" encoding="UTF-8"?>
<jmeterTestPlan version="1.2" properties="5.0" jmeter="5.6.3">
  <hashTree>
    <TestPlan guiclass="TestPlanGui" testclass="TestPlan" testname="Campus Ticket Load Test" enabled="true">
      {prop('TestPlan.comments', '100/50 并发基线 + 30 个报名用户；结果用于课程实践性能章节')}
      {bool_prop('TestPlan.functional_mode', False)}
      {bool_prop('TestPlan.serialize_threadgroups', True)}
      <elementProp name="TestPlan.user_defined_variables" elementType="Arguments" guiclass="ArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true">
        <collectionProp name="Arguments.arguments"/>
      </elementProp>
      {prop('TestPlan.user_define_classpath', '')}
    </TestPlan>
    <hashTree>
      <ConfigTestElement guiclass="HttpDefaultsGui" testclass="ConfigTestElement" testname="HTTP Request Defaults" enabled="true">
        <elementProp name="HTTPsampler.Arguments" elementType="Arguments" guiclass="HTTPArgumentsPanel" testclass="Arguments" testname="User Defined Variables" enabled="true">
          <collectionProp name="Arguments.arguments"/>
        </elementProp>
        {prop('HTTPSampler.domain', '127.0.0.1')}{prop('HTTPSampler.port', '')}
        {prop('HTTPSampler.protocol', 'http')}{prop('HTTPSampler.contentEncoding', 'UTF-8')}
        {prop('HTTPSampler.path', '')}{prop('HTTPSampler.concurrentPool', '6')}
        {prop('HTTPSampler.connect_timeout', '5000')}{prop('HTTPSampler.response_timeout', '20000')}
      </ConfigTestElement>
      <hashTree/>

      {thread_group("baseline-detail-20x5", 20, 2, 5)}
        {detail_direct}
      </hashTree>

      {thread_group("enroll-30-users", 30, 3, 1)}
        {login}
        {enroll}
      </hashTree>

      {thread_group("burst-detail-100x1", 100, 0, 1)}
        {detail_gateway}
      </hashTree>

      <ResultCollector guiclass="SummaryReport" testclass="ResultCollector" testname="Summary Report" enabled="true">
        {bool_prop('ResultCollector.error_logging', False)}
        <objProp><name>saveConfig</name><value class="SampleSaveConfiguration">
          <time>true</time><latency>true</latency><timestamp>true</timestamp><success>true</success>
          <label>true</label><code>true</code><message>true</message><threadName>true</threadName>
          <dataType>true</dataType><encoding>false</encoding><assertions>true</assertions>
          <subresults>true</subresults><responseData>false</responseData><samplerData>false</samplerData>
          <xml>false</xml><fieldNames>true</fieldNames><responseHeaders>false</responseHeaders>
          <requestHeaders>false</requestHeaders><responseDataOnError>false</responseDataOnError>
          <saveAssertionResultsFailureMessage>true</saveAssertionResultsFailureMessage>
          <assertionsResultsToSave>0</assertionsResultsToSave><bytes>true</bytes><sentBytes>true</sentBytes>
          <url>true</url><threadCounts>true</threadCounts><idleTime>true</idleTime><connectTime>true</connectTime>
        </value></objProp>
        {prop('filename', '')}
      </ResultCollector>
      <hashTree/>
    </hashTree>
  </hashTree>
</jmeterTestPlan>
'''
    return xml


if __name__ == "__main__":
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(test_plan(), encoding="utf-8")
    print("generated", OUT)
