"""Use a distinct recoverable Case request identity with the supplied runner."""
import os
import evaluate
original_create_run = evaluate.create_run

def identified_create_run(**kwargs):
    request_id = os.environ.get('KUMA_CASE_REQUEST_ID')
    if request_id:
        kwargs['case_request_id'] = request_id
    return original_create_run(**kwargs)

evaluate.create_run = identified_create_run
if __name__ == '__main__':
    evaluate.main()
